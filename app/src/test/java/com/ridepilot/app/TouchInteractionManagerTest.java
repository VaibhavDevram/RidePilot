package com.ridepilot.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.ridepilot.app.service.touch.GestureRequest;
import com.ridepilot.app.service.touch.TouchBackendStatus;
import com.ridepilot.app.service.touch.TouchExecutionCallback;
import com.ridepilot.app.service.touch.TouchExecutionResult;
import com.ridepilot.app.service.touch.TouchExecutionState;
import com.ridepilot.app.service.touch.TouchInteractionBackend;
import com.ridepilot.app.service.touch.TouchInteractionManager;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class TouchInteractionManagerTest {

    private static final class FakeAccessibilityDriver implements TouchInteractionManager.AccessibilityGestureDriver {
        boolean bound = true;
        boolean acceptQueue = true;
        boolean autoConfirm = true;
        boolean autoCancel = false;
        TouchInteractionManager.DriverCallback heldCallback;

        @Override
        public boolean isServiceBound() {
            return bound;
        }

        @Override
        public boolean dispatch(GestureRequest request, TouchInteractionManager.DriverCallback callback) {
            if (!bound || !acceptQueue) {
                return false;
            }
            heldCallback = callback;
            if (autoConfirm) {
                callback.onConfirmed();
            } else if (autoCancel) {
                callback.onCancelled("System cancelled gesture");
            }
            return true;
        }
    }

    private static final class FakeUiAutomationDriver implements TouchInteractionManager.UiAutomationDriver {
        boolean attached = false;
        boolean confirm = true;

        @Override
        public boolean isAttached() {
            return attached;
        }

        @Override
        public void dispatch(GestureRequest request, TouchInteractionManager.DriverCallback callback) {
            if (!attached) {
                callback.onFailure(TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE, "Not attached");
                return;
            }
            if (confirm) {
                callback.onConfirmed();
            } else {
                callback.onCancelled("UiAutomation cancelled");
            }
        }
    }

    @Test
    public void confirmsTapLongPressAndSwipeOnlyOnApiCallback() throws Exception {
        FakeAccessibilityDriver a11y = new FakeAccessibilityDriver();
        TouchInteractionManager manager = new TouchInteractionManager(a11y, new FakeUiAutomationDriver(), false);

        TouchExecutionResult tapRes = manager.execute(
                null,
                GestureRequest.tap(320f, 640f, 45L, true, "TapTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertTrue(tapRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, tapRes.getState());

        TouchExecutionResult lpRes = manager.execute(
                null,
                GestureRequest.longPress(320f, 640f, 650L, "LongPressTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertTrue(lpRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, lpRes.getState());

        TouchExecutionResult swipeRes = manager.execute(
                null,
                GestureRequest.swipe(120f, 900f, 820f, 900f, 280L, "SwipeTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertTrue(swipeRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, swipeRes.getState());
        assertTrue(manager.getInteractionLogs().size() >= 6);
    }

    @Test
    public void neverReportsSuccessWhenCancelledOrRejectedByApi() throws Exception {
        FakeAccessibilityDriver a11y = new FakeAccessibilityDriver();
        a11y.autoConfirm = false;
        a11y.autoCancel = true;
        TouchInteractionManager manager = new TouchInteractionManager(a11y, new FakeUiAutomationDriver(), false);

        AtomicInteger errorCount = new AtomicInteger();
        TouchExecutionResult cancelRes = manager.execute(
                null,
                GestureRequest.tap(200f, 300f, 45L, false, "CancelTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                new TouchExecutionCallback() {
                    @Override
                    public void onCompleted(TouchExecutionResult result) {
                        throw new AssertionError("Should not call onCompleted when cancelled");
                    }

                    @Override
                    public void onError(TouchExecutionResult errorResult) {
                        errorCount.incrementAndGet();
                    }
                }
        ).get(2, TimeUnit.SECONDS);

        assertFalse(cancelRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.CANCELLED, cancelRes.getState());
        assertEquals(TouchExecutionResult.ERROR_GESTURE_CANCELLED, cancelRes.getErrorCode());
        assertEquals(1, errorCount.get());

        a11y.autoCancel = false;
        a11y.acceptQueue = false;
        TouchExecutionResult rejectedRes = manager.execute(
                null,
                GestureRequest.tap(200f, 300f, 45L, false, "RejectTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertFalse(rejectedRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.FAILED, rejectedRes.getState());
        assertEquals(TouchExecutionResult.ERROR_DISPATCH_REJECTED, rejectedRes.getErrorCode());
    }

    @Test
    public void blocksDuplicateInFlightGestureUntilFirstCompletes() throws Exception {
        FakeAccessibilityDriver a11y = new FakeAccessibilityDriver();
        a11y.autoConfirm = false; // Hold in DISPATCHING
        TouchInteractionManager manager = new TouchInteractionManager(a11y, new FakeUiAutomationDriver(), false);

        var firstFuture = manager.execute(
                null,
                GestureRequest.tap(400f, 500f, 45L, false, "First"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        );
        assertEquals(TouchExecutionState.DISPATCHING, manager.getCurrentState());
        assertTrue(manager.isBusy());

        TouchExecutionResult duplicateRes = manager.execute(
                null,
                GestureRequest.tap(400f, 500f, 45L, false, "Second"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);

        assertFalse(duplicateRes.isConfirmedByApi());
        assertEquals(TouchExecutionResult.ERROR_DUPLICATE_IN_FLIGHT, duplicateRes.getErrorCode());
        assertTrue(manager.isBusy());

        a11y.heldCallback.onConfirmed();
        TouchExecutionResult firstRes = firstFuture.get(2, TimeUnit.SECONDS);
        assertTrue(firstRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, firstRes.getState());
        assertFalse(manager.isBusy());
    }

    @Test
    public void handlesServiceDisconnectionAndInterruptionCleanly() throws Exception {
        FakeAccessibilityDriver a11y = new FakeAccessibilityDriver();
        a11y.autoConfirm = false;
        TouchInteractionManager manager = new TouchInteractionManager(a11y, new FakeUiAutomationDriver(), false);

        var activeFuture = manager.execute(
                null,
                GestureRequest.longPress(300f, 300f, 650L, "DisconnectTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        );
        assertEquals(TouchExecutionState.DISPATCHING, manager.getCurrentState());

        a11y.bound = false;
        manager.detachAccessibilityService(null);

        TouchExecutionResult disconnectedRes = activeFuture.get(2, TimeUnit.SECONDS);
        assertFalse(disconnectedRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.DISCONNECTED, disconnectedRes.getState());
        assertEquals(TouchExecutionResult.ERROR_SERVICE_DISCONNECTED, disconnectedRes.getErrorCode());

        a11y.bound = true;
        var interruptedFuture = manager.execute(
                null,
                GestureRequest.tap(300f, 300f, 45L, false, "InterruptTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        );
        manager.notifyServiceInterrupted();

        TouchExecutionResult interruptedRes = interruptedFuture.get(2, TimeUnit.SECONDS);
        assertFalse(interruptedRes.isConfirmedByApi());
        assertEquals(TouchExecutionState.CANCELLED, interruptedRes.getState());
        assertEquals(TouchExecutionResult.ERROR_SERVICE_INTERRUPTED, interruptedRes.getErrorCode());
    }

    @Test
    public void timesOutWhenCallbackNeverArrives() throws Exception {
        FakeAccessibilityDriver a11y = new FakeAccessibilityDriver();
        a11y.autoConfirm = false;
        TouchInteractionManager manager = new TouchInteractionManager(a11y, new FakeUiAutomationDriver(), false);

        CountDownLatch errLatch = new CountDownLatch(1);
        AtomicReference<TouchExecutionResult> captured = new AtomicReference<>();
        manager.execute(
                null,
                GestureRequest.tap(100f, 100f, 20L, false, "TimeoutTest"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                new TouchExecutionCallback() {
                    @Override
                    public void onCompleted(TouchExecutionResult result) {
                        throw new AssertionError("Timeout should not report completed");
                    }

                    @Override
                    public void onError(TouchExecutionResult errorResult) {
                        captured.set(errorResult);
                        errLatch.countDown();
                    }
                }
        );

        assertTrue(errLatch.await(3, TimeUnit.SECONDS));
        assertNotNull(captured.get());
        assertFalse(captured.get().isConfirmedByApi());
        assertEquals(TouchExecutionResult.ERROR_TIMEOUT, captured.get().getErrorCode());
    }

    @Test
    public void validatesCoordinatesAndDurations() throws Exception {
        TouchInteractionManager manager = new TouchInteractionManager(
                new FakeAccessibilityDriver(),
                new FakeUiAutomationDriver(),
                false
        );

        TouchExecutionResult badCoords = manager.execute(
                null,
                GestureRequest.tap(-10f, 50f, 45L, false, "BadCoords"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertEquals(TouchExecutionResult.ERROR_INVALID_REQUEST, badCoords.getErrorCode());

        TouchExecutionResult badDuration = manager.execute(
                null,
                GestureRequest.tap(50f, 50f, 2L, false, "TooFast"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertEquals(TouchExecutionResult.ERROR_INVALID_REQUEST, badDuration.getErrorCode());

        TouchExecutionResult shortSwipe = manager.execute(
                null,
                GestureRequest.swipe(100f, 100f, 105f, 105f, 250L, "ShortSwipe"),
                TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
                null
        ).get(2, TimeUnit.SECONDS);
        assertEquals(TouchExecutionResult.ERROR_INVALID_REQUEST, shortSwipe.getErrorCode());
    }

    @Test
    public void uiAutomationAndInputManagerReportHonestPrivilegeRequirements() throws Exception {
        FakeUiAutomationDriver uiAuto = new FakeUiAutomationDriver();
        TouchInteractionManager manager = new TouchInteractionManager(new FakeAccessibilityDriver(), uiAuto, false);

        TouchExecutionResult unattachedUiAuto = manager.execute(
                null,
                GestureRequest.tap(250f, 250f, 45L, false, "NoUiAuto"),
                TouchInteractionBackend.UI_AUTOMATION,
                null
        ).get(2, TimeUnit.SECONDS);
        assertFalse(unattachedUiAuto.isConfirmedByApi());
        assertEquals(TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE, unattachedUiAuto.getErrorCode());

        TouchExecutionResult inputMgrDenied = manager.execute(
                null,
                GestureRequest.tap(250f, 250f, 45L, false, "NoInjectEvents"),
                TouchInteractionBackend.INPUT_MANAGER,
                null
        ).get(2, TimeUnit.SECONDS);
        assertFalse(inputMgrDenied.isConfirmedByApi());
        assertEquals(TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE, inputMgrDenied.getErrorCode());

        uiAuto.attached = true;
        TouchExecutionResult attachedUiAuto = manager.execute(
                null,
                GestureRequest.tap(250f, 250f, 45L, false, "WithUiAuto"),
                TouchInteractionBackend.UI_AUTOMATION,
                null
        ).get(2, TimeUnit.SECONDS);
        assertTrue(attachedUiAuto.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, attachedUiAuto.getState());

        List<TouchBackendStatus> statuses = manager.inspectBackendStatuses(null);
        assertEquals(3, statuses.size());
    }
}
