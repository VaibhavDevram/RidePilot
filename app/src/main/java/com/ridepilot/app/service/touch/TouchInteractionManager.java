package com.ridepilot.app.service.touch;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.UiAutomation;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;

import com.ridepilot.app.core.permissions.PermissionHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Modular touch-interaction manager for RidePilot.
 *
 * <p>Architectural reality on Android 12-16:
 * <ul>
 *   <li>{@link TouchInteractionBackend#ACCESSIBILITY_DISPATCH_GESTURE}: Uses the documented
 *   {@code AccessibilityService.dispatchGesture()} API (API 24+). Works in ordinary third-party
 *   APKs when enabled by the driver with {@code android:canPerformGestures="true"}.</li>
 *   <li>{@link TouchInteractionBackend#UI_AUTOMATION}: Only available when an active
 *   {@link UiAutomation} handle from an {@code Instrumentation} host ({@code am instrument}) is
 *   attached; unavailable in normal third-party app launches.</li>
 *   <li>{@link TouchInteractionBackend#INPUT_MANAGER}: Hidden {@code injectInputEvent()} requires
 *   {@code signature|privileged} permission {@code android.permission.INJECT_EVENTS} or ADB shell
 *   UID 2000; unavailable in normal third-party APKs.</li>
 * </ul>
 *
 * <p>All gesture dispatches enforce single-flight duplicate protection, explicit execution state,
 * timeout/disconnection/interruption recovery, bounded interaction logging, and strict
 * API-confirmation-only success reporting.
 */
public class TouchInteractionManager {

    private static final String TAG = "TouchInteractionMgr";
    private static final String PERMISSION_INJECT_EVENTS = "android.permission.INJECT_EVENTS";
    private static final long TIMEOUT_MARGIN_MS = 1_500L;
    private static final int MAX_LOG_ENTRIES = 100;

    /**
     * Abstraction for accessibility gesture dispatch so unit tests can run on pure JVM.
     */
    public interface AccessibilityGestureDriver {
        boolean isServiceBound();

        boolean dispatch(GestureRequest request, DriverCallback callback);
    }

    /**
     * Abstraction for UiAutomation execution so instrumentation tests and unit tests share one path.
     */
    public interface UiAutomationDriver {
        boolean isAttached();

        void dispatch(GestureRequest request, DriverCallback callback);
    }

    /**
     * Internal completion bridge used by gesture drivers.
     */
    public interface DriverCallback {
        void onConfirmed();

        void onCancelled(String reason);

        void onFailure(String errorCode, String reason);
    }

    /**
     * Listener notified on state changes, terminal execution results, or new log entries.
     */
    public interface StateListener {
        void onSnapshotUpdated(
                TouchExecutionState state,
                boolean accessibilityBound,
                boolean uiAutomationAttached,
                TouchExecutionResult lastResult,
                List<TouchLogEntry> logs
        );
    }

    private static final class ActiveSession {
        final long id;
        final GestureRequest request;
        final TouchInteractionBackend backend;
        final long startedAtMillis;
        final TouchExecutionCallback userCallback;
        final CompletableFuture<TouchExecutionResult> future;
        ScheduledFuture<?> timeoutTask;
        boolean finished;

        ActiveSession(
                long id,
                GestureRequest request,
                TouchInteractionBackend backend,
                long startedAtMillis,
                TouchExecutionCallback userCallback,
                CompletableFuture<TouchExecutionResult> future
        ) {
            this.id = id;
            this.request = request;
            this.backend = backend;
            this.startedAtMillis = startedAtMillis;
            this.userCallback = userCallback;
            this.future = future;
        }
    }

    private static volatile TouchInteractionManager instance;

    public static TouchInteractionManager getInstance() {
        TouchInteractionManager local = instance;
        if (local == null) {
            synchronized (TouchInteractionManager.class) {
                local = instance;
                if (local == null) {
                    local = new TouchInteractionManager();
                    instance = local;
                }
            }
        }
        return local;
    }

    private final Object stateLock = new Object();
    private final AtomicLong sessionSeq = new AtomicLong(0L);
    private final Deque<TouchLogEntry> logs = new ArrayDeque<>(MAX_LOG_ENTRIES);
    private final CopyOnWriteArrayList<StateListener> listeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "RidePilot-TouchWatchdog");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService uiAutomationExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "RidePilot-UiAutomationWorker");
        t.setDaemon(true);
        return t;
    });
    private final BooleanSupplier logToLogcat;

    private AccessibilityGestureDriver accessibilityDriver;
    private UiAutomationDriver uiAutomationDriver;
    private volatile AccessibilityService boundAccessibilityService;
    private volatile UiAutomation attachedUiAutomation;
    private volatile TouchExecutionState currentState = TouchExecutionState.IDLE;
    private volatile TouchExecutionResult lastResult;
    private ActiveSession activeSession;

    private Handler lazyMainHandler;

    private TouchInteractionManager() {
        this.logToLogcat = () -> true;
        this.accessibilityDriver = new DefaultAndroidAccessibilityDriver();
        this.uiAutomationDriver = new DefaultUiAutomationDriver();
    }

    /**
     * Test-friendly constructor that avoids touching Android framework static singletons on JVM.
     */
    public TouchInteractionManager(
            AccessibilityGestureDriver accessibilityDriver,
            UiAutomationDriver uiAutomationDriver,
            boolean enableLogcat
    ) {
        this.accessibilityDriver = Objects.requireNonNull(accessibilityDriver, "accessibilityDriver");
        this.uiAutomationDriver = Objects.requireNonNull(uiAutomationDriver, "uiAutomationDriver");
        this.logToLogcat = () -> enableLogcat;
    }

    public void attachAccessibilityService(AccessibilityService service) {
        if (service == null) return;
        boundAccessibilityService = service;
        synchronized (stateLock) {
            if (currentState == TouchExecutionState.DISCONNECTED) {
                currentState = TouchExecutionState.IDLE;
            }
            appendLogLocked(
                    currentState,
                    TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                    "AccessibilityService connected",
                    service.getClass().getSimpleName() + " attached (API " + Build.VERSION.SDK_INT + ")",
                    true
            );
        }
        notifyListeners();
    }

    public void detachAccessibilityService(AccessibilityService service) {
        if (service != null && boundAccessibilityService != null && boundAccessibilityService != service) {
            return;
        }
        boundAccessibilityService = null;
        failInFlightSession(
                TouchExecutionState.DISCONNECTED,
                TouchExecutionResult.ERROR_SERVICE_DISCONNECTED,
                "AccessibilityService disconnected before gesture completed."
        );
        synchronized (stateLock) {
            if (activeSession == null) {
                currentState = TouchExecutionState.DISCONNECTED;
                appendLogLocked(
                        TouchExecutionState.DISCONNECTED,
                        TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                        "AccessibilityService disconnected",
                        "Service unbound or destroyed.",
                        false
                );
            }
        }
        notifyListeners();
    }

    public void notifyServiceInterrupted() {
        failInFlightSession(
                TouchExecutionState.CANCELLED,
                TouchExecutionResult.ERROR_SERVICE_INTERRUPTED,
                "AccessibilityService interrupted by system during gesture execution."
        );
    }

    /**
     * Attaches an active {@link UiAutomation} handle (legitimately obtained only from Instrumentation).
     */
    public void attachUiAutomation(UiAutomation uiAutomation) {
        attachedUiAutomation = uiAutomation;
        synchronized (stateLock) {
            appendLogLocked(
                    currentState,
                    TouchInteractionBackend.UI_AUTOMATION,
                    uiAutomation != null ? "UiAutomation attached" : "UiAutomation detached",
                    uiAutomation != null
                            ? "Active Instrumentation UiAutomation handle registered."
                            : "Instrumentation UiAutomation handle cleared.",
                    uiAutomation != null
            );
        }
        notifyListeners();
    }

    public boolean isAccessibilityServiceBound() {
        return accessibilityDriver.isServiceBound();
    }

    public boolean isUiAutomationAttached() {
        return uiAutomationDriver.isAttached();
    }

    public TouchExecutionState getCurrentState() {
        return currentState;
    }

    public boolean isBusy() {
        synchronized (stateLock) {
            return activeSession != null && !activeSession.finished;
        }
    }

    public TouchExecutionResult getLastResult() {
        return lastResult;
    }

    public List<TouchLogEntry> getInteractionLogs() {
        synchronized (stateLock) {
            return Collections.unmodifiableList(new ArrayList<>(logs));
        }
    }

    public void clearLogs() {
        synchronized (stateLock) {
            logs.clear();
        }
        notifyListeners();
    }

    public void addStateListener(StateListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            listener.onSnapshotUpdated(
                    currentState,
                    isAccessibilityServiceBound(),
                    isUiAutomationAttached(),
                    lastResult,
                    getInteractionLogs()
            );
        }
    }

    public void removeStateListener(StateListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /**
     * Evaluates all three Android touch mechanisms honestly without assuming privileged API access.
     */
    public List<TouchBackendStatus> inspectBackendStatuses(Context context) {
        boolean a11ySettingEnabled = context != null && PermissionHelper.INSTANCE.isAccessibilityServiceEnabled(context);
        boolean a11yBound = isAccessibilityServiceBound();
        boolean uiAutomationReady = isUiAutomationAttached();
        boolean hasInjectEvents = hasInjectEventsPermission(context);

        List<TouchBackendStatus> list = new ArrayList<>(3);
        String a11ySummary;
        if (a11yBound) {
            a11ySummary = "Ready: RideAccessibilityService is bound and canPerformGestures=true.";
        } else if (a11ySettingEnabled) {
            a11ySummary = "Enabled in Settings, waiting for system Accessibility binder attachment.";
        } else {
            a11ySummary = "Unavailable: Enable RidePilot Accessibility Service in Settings.";
        }
        list.add(new TouchBackendStatus(
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                a11yBound,
                true,
                a11ySummary,
                "BIND_ACCESSIBILITY_SERVICE + user Accessibility opt-in + canPerformGestures=true",
                "API 24+ (full Android 12-16 support; blocked only if obscured by untrusted overlays)"
        ));

        list.add(new TouchBackendStatus(
                TouchInteractionBackend.UI_AUTOMATION,
                uiAutomationReady,
                false,
                uiAutomationReady
                        ? "Attached: Active Instrumentation UiAutomation bridge available."
                        : "Unavailable in normal APK: Requires am instrument / Instrumentation host.",
                "android.app.Instrumentation + IUiAutomationConnection (ADB shell or instrumentation runner)",
                "Android 12-16: Available inside androidTest/am instrument; inaccessible to launcher APKs."
        ));

        list.add(new TouchBackendStatus(
                TouchInteractionBackend.INPUT_MANAGER,
                hasInjectEvents,
                false,
                hasInjectEvents
                        ? "INJECT_EVENTS permission granted (privileged/system context)."
                        : "Unavailable: Requires android.permission.INJECT_EVENTS (signature|privileged or shell UID 2000).",
                "android.permission.INJECT_EVENTS + @hide InputManager.injectInputEvent()",
                "Android 12-16: Hidden API restricted & INJECT_EVENTS denied to third-party APKs."
        ));

        return list;
    }

    public boolean hasInjectEventsPermission(Context context) {
        if (context == null) return false;
        try {
            return context.checkSelfPermission(PERMISSION_INJECT_EVENTS) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Executes a configured gesture on the selected backend and strictly requires API confirmation.
     */
    public CompletableFuture<TouchExecutionResult> execute(
            Context context,
            GestureRequest request,
            TouchInteractionBackend backend,
            TouchExecutionCallback callback
    ) {
        CompletableFuture<TouchExecutionResult> future = new CompletableFuture<>();
        long now = System.currentTimeMillis();

        if (backend == null) {
            return rejectImmediately(
                    request,
                    TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                    TouchExecutionState.FAILED,
                    TouchExecutionResult.ERROR_INVALID_REQUEST,
                    "Backend must not be null.",
                    callback,
                    future,
                    now
            );
        }

        if (request == null) {
            return rejectImmediately(
                    null,
                    backend,
                    TouchExecutionState.FAILED,
                    TouchExecutionResult.ERROR_INVALID_REQUEST,
                    "GestureRequest must not be null.",
                    callback,
                    future,
                    now
            );
        }

        String validationError = request.validate();
        if (validationError != null) {
            return rejectImmediately(
                    request,
                    backend,
                    TouchExecutionState.FAILED,
                    TouchExecutionResult.ERROR_INVALID_REQUEST,
                    validationError,
                    callback,
                    future,
                    now
            );
        }

        if (backend == TouchInteractionBackend.INPUT_MANAGER && !hasInjectEventsPermission(context)) {
            return rejectImmediately(
                    request,
                    backend,
                    TouchExecutionState.FAILED,
                    TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE,
                    "InputManager.injectInputEvent() requires android.permission.INJECT_EVENTS (signature|privileged or ADB shell UID 2000). Unavailable to ordinary third-party APKs on Android 12-16.",
                    callback,
                    future,
                    now
            );
        }

        if (backend == TouchInteractionBackend.UI_AUTOMATION && !uiAutomationDriver.isAttached()) {
            return rejectImmediately(
                    request,
                    backend,
                    TouchExecutionState.FAILED,
                    TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE,
                    "UiAutomation requires an active Instrumentation runner (am instrument / androidTest). It cannot be obtained by a normal third-party APK.",
                    callback,
                    future,
                    now
            );
        }

        if (backend == TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE && !accessibilityDriver.isServiceBound()) {
            return rejectImmediately(
                    request,
                    backend,
                    TouchExecutionState.DISCONNECTED,
                    TouchExecutionResult.ERROR_SERVICE_DISCONNECTED,
                    "RideAccessibilityService is not bound. Enable RidePilot Accessibility Service in system settings.",
                    callback,
                    future,
                    now
            );
        }

        final ActiveSession session;
        synchronized (stateLock) {
            if (activeSession != null && !activeSession.finished) {
                TouchExecutionResult dup = new TouchExecutionResult(
                        request,
                        backend,
                        TouchExecutionState.FAILED,
                        false,
                        0L,
                        TouchExecutionResult.ERROR_DUPLICATE_IN_FLIGHT,
                        "Duplicate gesture blocked while another gesture (" +
                                activeSession.request.toShortSummary() + ") is already executing.",
                        now
                );
                appendLogLocked(
                        TouchExecutionState.FAILED,
                        backend,
                        "Duplicate blocked: " + request.toShortSummary(),
                        dup.getMessage(),
                        false
                );
                safeLogWarn(dup.getMessage());
                if (callback != null) {
                    callback.onError(dup);
                }
                future.complete(dup);
                notifyListeners();
                return future;
            }

            long id = sessionSeq.incrementAndGet();
            session = new ActiveSession(id, request, backend, now, callback, future);
            activeSession = session;
            currentState = TouchExecutionState.DISPATCHING;
            appendLogLocked(
                    TouchExecutionState.DISPATCHING,
                    backend,
                    "Dispatching " + request.toShortSummary(),
                    "Awaiting API confirmation callback...",
                    false
            );

            long timeoutMs = request.getDurationMs() + TIMEOUT_MARGIN_MS;
            session.timeoutTask = scheduler.schedule(
                    () -> finishSession(
                            session,
                            TouchExecutionState.FAILED,
                            false,
                            TouchExecutionResult.ERROR_TIMEOUT,
                            "Timed out after " + timeoutMs + " ms waiting for API confirmation."
                    ),
                    timeoutMs,
                    TimeUnit.MILLISECONDS
            );
        }

        if (callback != null) {
            callback.onStateChanged(TouchExecutionState.DISPATCHING);
        }
        notifyListeners();

        DriverCallback driverCallback = new DriverCallback() {
            @Override
            public void onConfirmed() {
                finishSession(
                        session,
                        TouchExecutionState.COMPLETED,
                        true,
                        TouchExecutionResult.ERROR_NONE,
                        backend.getDisplayName() + " confirmed gesture completion."
                );
            }

            @Override
            public void onCancelled(String reason) {
                finishSession(
                        session,
                        TouchExecutionState.CANCELLED,
                        false,
                        TouchExecutionResult.ERROR_GESTURE_CANCELLED,
                        reason != null ? reason : "Gesture cancelled by system input dispatcher."
                );
            }

            @Override
            public void onFailure(String errorCode, String reason) {
                finishSession(
                        session,
                        TouchExecutionState.FAILED,
                        false,
                        errorCode != null ? errorCode : TouchExecutionResult.ERROR_EXECUTION_EXCEPTION,
                        reason != null ? reason : "Gesture dispatch failed."
                );
            }
        };

        try {
            if (backend == TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE) {
                boolean queued = accessibilityDriver.dispatch(request, driverCallback);
                if (!queued) {
                    finishSession(
                            session,
                            TouchExecutionState.FAILED,
                            false,
                            TouchExecutionResult.ERROR_DISPATCH_REJECTED,
                            "AccessibilityService.dispatchGesture() returned false (rejected/not queued)."
                    );
                }
            } else if (backend == TouchInteractionBackend.UI_AUTOMATION) {
                uiAutomationDriver.dispatch(request, driverCallback);
            } else {
                // Even if a privileged build ever granted INJECT_EVENTS, refuse hidden reflection bypass.
                finishSession(
                        session,
                        TouchExecutionState.FAILED,
                        false,
                        TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE,
                        "Public InputManager SDK exposes no documented cross-app injection API; use Accessibility dispatchGesture() or Instrumentation UiAutomation."
                );
            }
        } catch (Throwable t) {
            finishSession(
                    session,
                    TouchExecutionState.FAILED,
                    false,
                    TouchExecutionResult.ERROR_EXECUTION_EXCEPTION,
                    "Exception dispatching gesture: " + t.getMessage()
            );
        }

        return future;
    }

    /**
     * Cancels any active in-flight wait cleanly (e.g. caller timeout or service teardown).
     */
    public void cancelActiveGesture(String reason) {
        failInFlightSession(
                TouchExecutionState.CANCELLED,
                TouchExecutionResult.ERROR_TIMEOUT,
                reason != null ? reason : "Active gesture cancelled by caller."
        );
    }

    private CompletableFuture<TouchExecutionResult> rejectImmediately(
            GestureRequest request,
            TouchInteractionBackend backend,
            TouchExecutionState terminalState,
            String errorCode,
            String message,
            TouchExecutionCallback callback,
            CompletableFuture<TouchExecutionResult> future,
            long now
    ) {
        TouchExecutionResult result = new TouchExecutionResult(
                request,
                backend,
                terminalState,
                false,
                0L,
                errorCode,
                message,
                now
        );
        synchronized (stateLock) {
            if (activeSession == null || activeSession.finished) {
                currentState = terminalState;
            }
            lastResult = result;
            appendLogLocked(
                    terminalState,
                    backend,
                    request != null ? "Rejected " + request.toShortSummary() : "Rejected invalid request",
                    errorCode + ": " + message,
                    false
            );
        }
        safeLogWarn(errorCode + ": " + message);
        if (callback != null) {
            callback.onStateChanged(terminalState);
            callback.onError(result);
        }
        future.complete(result);
        notifyListeners();
        return future;
    }

    private void failInFlightSession(TouchExecutionState state, String errorCode, String reason) {
        ActiveSession session;
        synchronized (stateLock) {
            session = activeSession;
        }
        if (session != null) {
            finishSession(session, state, false, errorCode, reason);
        }
    }

    private void finishSession(
            ActiveSession session,
            TouchExecutionState terminalState,
            boolean confirmedByApi,
            String errorCode,
            String message
    ) {
        final TouchExecutionResult result;
        synchronized (stateLock) {
            if (session.finished) {
                return;
            }
            session.finished = true;
            if (session.timeoutTask != null) {
                session.timeoutTask.cancel(false);
            }
            if (activeSession == session) {
                activeSession = null;
                currentState = terminalState;
            }
            long latencyMs = Math.max(0L, System.currentTimeMillis() - session.startedAtMillis);
            boolean strictConfirm = confirmedByApi && terminalState == TouchExecutionState.COMPLETED;
            result = new TouchExecutionResult(
                    session.request,
                    session.backend,
                    terminalState,
                    strictConfirm,
                    latencyMs,
                    errorCode,
                    message,
                    System.currentTimeMillis()
            );
            lastResult = result;
            appendLogLocked(
                    terminalState,
                    session.backend,
                    (strictConfirm ? "Confirmed " : "Failed ") + session.request.toShortSummary() +
                            " (" + latencyMs + "ms)",
                    errorCode + ": " + message,
                    strictConfirm
            );
        }

        if (result.isConfirmedByApi()) {
            safeLogInfo("Confirmed: " + session.request.toShortSummary() + " in " + result.getLatencyMs() + "ms");
            if (session.userCallback != null) {
                session.userCallback.onStateChanged(terminalState);
                session.userCallback.onCompleted(result);
            }
        } else {
            safeLogWarn(terminalState + " [" + errorCode + "]: " + message);
            if (session.userCallback != null) {
                session.userCallback.onStateChanged(terminalState);
                session.userCallback.onError(result);
            }
        }
        session.future.complete(result);
        notifyListeners();
    }

    private void appendLogLocked(
            TouchExecutionState state,
            TouchInteractionBackend backend,
            String actionSummary,
            String detail,
            boolean confirmedByApi
    ) {
        if (logs.size() >= MAX_LOG_ENTRIES) {
            logs.removeFirst();
        }
        logs.addLast(new TouchLogEntry(
                System.currentTimeMillis(),
                state,
                backend,
                actionSummary,
                detail,
                confirmedByApi
        ));
    }

    private void notifyListeners() {
        TouchExecutionState stateSnapshot;
        TouchExecutionResult resultSnapshot;
        List<TouchLogEntry> logSnapshot;
        synchronized (stateLock) {
            stateSnapshot = currentState;
            resultSnapshot = lastResult;
            logSnapshot = Collections.unmodifiableList(new ArrayList<>(logs));
        }
        boolean bound = isAccessibilityServiceBound();
        boolean uiAuto = isUiAutomationAttached();
        for (StateListener listener : listeners) {
            try {
                listener.onSnapshotUpdated(stateSnapshot, bound, uiAuto, resultSnapshot, logSnapshot);
            } catch (Throwable ignored) {
                // Keep listener dispatch resilient
            }
        }
    }

    private Handler getMainHandler() {
        Handler local = lazyMainHandler;
        if (local == null) {
            synchronized (this) {
                local = lazyMainHandler;
                if (local == null) {
                    local = new Handler(Looper.getMainLooper());
                    lazyMainHandler = local;
                }
            }
        }
        return local;
    }

    private void safeLogInfo(String msg) {
        if (logToLogcat.getAsBoolean()) {
            try {
                Log.i(TAG, msg);
            } catch (Throwable ignored) {
            }
        }
    }

    private void safeLogWarn(String msg) {
        if (logToLogcat.getAsBoolean()) {
            try {
                Log.w(TAG, msg);
            } catch (Throwable ignored) {
            }
        }
    }

    private final class DefaultAndroidAccessibilityDriver implements AccessibilityGestureDriver {
        @Override
        public boolean isServiceBound() {
            return boundAccessibilityService != null;
        }

        @Override
        public boolean dispatch(GestureRequest request, DriverCallback callback) {
            AccessibilityService service = boundAccessibilityService;
            if (service == null) {
                return false;
            }
            Path path = new Path();
            path.moveTo(request.getStartX(), request.getStartY());
            if (request.getType() == GestureType.SWIPE) {
                path.lineTo(request.getEndX(), request.getEndY());
            } else if (request.getType() == GestureType.TAP && request.isMicroMove()) {
                path.lineTo(request.getStartX() + 1.5f, request.getStartY() + 1f);
            }

            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(
                    path,
                    0L,
                    request.getDurationMs()
            );
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();

            return service.dispatchGesture(
                    gesture,
                    new AccessibilityService.GestureResultCallback() {
                        @Override
                        public void onCompleted(GestureDescription gestureDescription) {
                            callback.onConfirmed();
                        }

                        @Override
                        public void onCancelled(GestureDescription gestureDescription) {
                            callback.onCancelled("Accessibility GestureResultCallback.onCancelled() invoked.");
                        }
                    },
                    getMainHandler()
            );
        }
    }

    private final class DefaultUiAutomationDriver implements UiAutomationDriver {
        @Override
        public boolean isAttached() {
            return attachedUiAutomation != null;
        }

        @Override
        public void dispatch(GestureRequest request, DriverCallback callback) {
            UiAutomation automation = attachedUiAutomation;
            if (automation == null) {
                callback.onFailure(
                        TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE,
                        "No UiAutomation handle attached."
                );
                return;
            }
            uiAutomationExecutor.execute(() -> {
                try {
                    long downTime = SystemClock.uptimeMillis();
                    MotionEvent down = MotionEvent.obtain(
                            downTime,
                            downTime,
                            MotionEvent.ACTION_DOWN,
                            request.getStartX(),
                            request.getStartY(),
                            0
                    );
                    down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    boolean downOk = automation.injectInputEvent(down, true);
                    down.recycle();
                    if (!downOk) {
                        callback.onFailure(
                                TouchExecutionResult.ERROR_DISPATCH_REJECTED,
                                "UiAutomation.injectInputEvent(ACTION_DOWN) returned false."
                        );
                        return;
                    }

                    if (request.getType() == GestureType.SWIPE) {
                        int steps = Math.max(4, (int) (request.getDurationMs() / 16L));
                        long stepSleepMs = Math.max(4L, request.getDurationMs() / steps);
                        for (int i = 1; i <= steps; i++) {
                            float fraction = (float) i / steps;
                            float x = request.getStartX() + (request.getEndX() - request.getStartX()) * fraction;
                            float y = request.getStartY() + (request.getEndY() - request.getStartY()) * fraction;
                            Thread.sleep(stepSleepMs);
                            long t = SystemClock.uptimeMillis();
                            MotionEvent move = MotionEvent.obtain(downTime, t, MotionEvent.ACTION_MOVE, x, y, 0);
                            move.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                            boolean moveOk = automation.injectInputEvent(move, true);
                            move.recycle();
                            if (!moveOk) {
                                callback.onFailure(
                                        TouchExecutionResult.ERROR_DISPATCH_REJECTED,
                                        "UiAutomation.injectInputEvent(ACTION_MOVE) returned false."
                                );
                                return;
                            }
                        }
                    } else {
                        Thread.sleep(request.getDurationMs());
                    }

                    long upTime = SystemClock.uptimeMillis();
                    float upX = request.getType() == GestureType.SWIPE ? request.getEndX() : request.getStartX();
                    float upY = request.getType() == GestureType.SWIPE ? request.getEndY() : request.getStartY();
                    MotionEvent up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, upX, upY, 0);
                    up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    boolean upOk = automation.injectInputEvent(up, true);
                    up.recycle();
                    if (!upOk) {
                        callback.onFailure(
                                TouchExecutionResult.ERROR_DISPATCH_REJECTED,
                                "UiAutomation.injectInputEvent(ACTION_UP) returned false."
                        );
                        return;
                    }
                    callback.onConfirmed();
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    callback.onCancelled("UiAutomation injection interrupted.");
                } catch (Throwable t) {
                    callback.onFailure(
                            TouchExecutionResult.ERROR_EXECUTION_EXCEPTION,
                            "UiAutomation error: " + t.getMessage()
                    );
                }
            });
        }
    }
}
