package com.ridepilot.app.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.data.remote.DualOtpChallengeResult
import com.ridepilot.app.ui.theme.LocalRidePilotColors

enum class ContactChangeMode {
    PHONE,
    EMAIL
}

@Composable
fun DualOtpContactChangeDialog(
    mode: ContactChangeMode,
    currentPhone: String,
    currentGmail: String,
    isBusy: Boolean,
    errorMessage: String?,
    dualOtpChallenge: DualOtpChallengeResult?,
    onRequestChange: (newValue: String) -> Unit,
    onConfirmChange: (newValue: String, oldOtp: String, newOtp: String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalRidePilotColors.current
    var newValue by remember { mutableStateOf("") }
    var oldOtp by remember { mutableStateOf("") }
    var newOtp by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val invalidPhoneMsg = appString(R.string.invalid_phone_error)
    val invalidGmailMsg = appString(R.string.invalid_gmail_error)
    val invalidOtpMsg = appString(R.string.invalid_otp_error)

    val gmailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!picked.isNullOrBlank()) {
                newValue = picked
                localError = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (mode == ContactChangeMode.PHONE) {
                    appString(R.string.dual_otp_phone_title)
                } else {
                    appString(R.string.dual_otp_email_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dualOtpChallenge == null) {
                    if (mode == ContactChangeMode.PHONE) {
                        Text(
                            text = appString(R.string.linked_mobile_label, currentPhone),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        OutlinedTextField(
                            value = newValue,
                            onValueChange = { input ->
                                newValue = input.filter { it.isDigit() }.take(10)
                                localError = null
                            },
                            label = { Text(appString(R.string.new_phone_label)) },
                            prefix = { Text("+91 ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = appString(R.string.linked_gmail_label, currentGmail),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        OutlinedButton(
                            onClick = {
                                val intent = AccountManager.newChooseAccountIntent(
                                    null, null, arrayOf("com.google"),
                                    null, null, null, null
                                )
                                gmailPickerLauncher.launch(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.choose_gmail_button))
                        }
                        OutlinedTextField(
                            value = newValue,
                            onValueChange = {
                                newValue = it
                                localError = null
                            },
                            label = { Text(appString(R.string.new_gmail_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    if (!dualOtpChallenge.devOldOtp.isNullOrBlank() && !dualOtpChallenge.devNewOtp.isNullOrBlank()) {
                        Text(
                            text = "Dev OTPs — Current: ${dualOtpChallenge.devOldOtp} • New: ${dualOtpChallenge.devNewOtp}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.onlineGreen
                        )
                    }
                    OutlinedTextField(
                        value = oldOtp,
                        onValueChange = { oldOtp = it.filter { c -> c.isDigit() }.take(6) },
                        label = {
                            Text(
                                appString(
                                    R.string.old_otp_label,
                                    if (mode == ContactChangeMode.PHONE) currentPhone else currentGmail
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newOtp,
                        onValueChange = { newOtp = it.filter { c -> c.isDigit() }.take(6) },
                        label = {
                            Text(appString(R.string.new_otp_label, newValue))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val shownError = localError ?: errorMessage
                if (!shownError.isNullOrBlank()) {
                    Text(
                        text = shownError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.dangerRed
                    )
                }
            }
        },
        confirmButton = {
            if (dualOtpChallenge == null) {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        if (mode == ContactChangeMode.PHONE) {
                            val valid = newValue.length == 10 && newValue.first() in listOf('6', '7', '8', '9')
                            if (!valid) localError = invalidPhoneMsg else onRequestChange(newValue)
                        } else {
                            if (!Patterns.EMAIL_ADDRESS.matcher(newValue.trim()).matches()) {
                                localError = invalidGmailMsg
                            } else {
                                onRequestChange(newValue.trim())
                            }
                        }
                    }
                ) {
                    Text(appString(R.string.send_both_otps))
                }
            } else {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        if (oldOtp.length != 6 || newOtp.length != 6) {
                            localError = invalidOtpMsg
                        } else {
                            onConfirmChange(newValue.trim(), oldOtp, newOtp)
                        }
                    }
                ) {
                    Text(appString(R.string.confirm_change_button))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.cancel))
            }
        }
    )
}
