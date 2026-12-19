package com.ridepilot.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.ridepilot.app.service.touch.GestureRequest;
import com.ridepilot.app.service.touch.TouchBackendStatus;
import com.ridepilot.app.service.touch.TouchExecutionResult;
import com.ridepilot.app.service.touch.TouchExecutionState;
import com.ridepilot.app.service.touch.TouchInteractionBackend;
import com.ridepilot.app.service.touch.TouchInteractionManager;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Verifies TouchInteractionManager inside an active Android Instrumentation process where UiAutomation exists,
 * while confirming InputManager INJECT_EVENTS remains denied to ordinary third-party APKs.
 */
@RunWith(AndroidJUnit4.class)
public class TouchInteractionUiAutomationTest {

    @After
    public void tearDown() {
        TouchInteractionManager.getInstance().attachUiAutomation(null);
    }

    @Test
    public void inspectsPrivilegesAndExecutesTapViaAttachedUiAutomation() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiAutomation uiAutomation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        TouchInteractionManager manager = TouchInteractionManager.getInstance();

        // InputManager INJECT_EVENTS is signature|privileged -> must not be available to ordinary APK
        assertFalse(manager.hasInjectEventsPermission(context));
        TouchExecutionResult inputMgrResult = manager.execute(
                context,
                GestureRequest.tap(100f, 100f, 45L, false, "InputMgrProbe"),
                TouchInteractionBackend.INPUT_MANAGER,
                null
        ).get(3, TimeUnit.SECONDS);
        assertFalse(inputMgrResult.isConfirmedByApi());
        assertEquals(TouchExecutionResult.ERROR_PRIVILEGE_UNAVAILABLE, inputMgrResult.getErrorCode());

        // Attach Instrumentation UiAutomation and confirm real injection
        manager.attachUiAutomation(uiAutomation);
        List<TouchBackendStatus> statuses = manager.inspectBackendStatuses(context);
        TouchBackendStatus uiAutoStatus = statuses.stream()
                .filter(s -> s.getBackend() == TouchInteractionBackend.UI_AUTOMATION)
                .findFirst()
                .orElseThrow();
        assertTrue(uiAutoStatus.isAvailable());

        TouchExecutionResult tapResult = manager.execute(
                context,
                GestureRequest.tap(120f, 320f, 45L, false, "InstrumentedTap"),
                TouchInteractionBackend.UI_AUTOMATION,
                null
        ).get(5, TimeUnit.SECONDS);
        assertTrue(tapResult.isConfirmedByApi());
        assertEquals(TouchExecutionState.COMPLETED, tapResult.getState());
    }
}
