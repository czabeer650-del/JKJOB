package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PhoneUtils
import com.example.data.linkOrSignInWithPhoneOtp
import com.example.data.sendPhoneVerificationOtp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun PhoneOtpVerificationCard(
    initialPhone: String,
    title: String = "Mobile OTP (+91 SMS)",
    subtitle: String = "Uses Firebase Phone Authentication with reCAPTCHA / Play Integrity.",
    onVerified: (normalizedPhone: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var phone by remember(initialPhone) {
        mutableStateOf(initialPhone.removePrefix("91").take(10))
    }
    var smsCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sms,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = phone,
                onValueChange = {
                    phone = it.filter { ch -> ch.isDigit() }.take(15)
                    errorMessage = null
                },
                label = { Text("10-digit Mobile Number (+91)") },
                placeholder = { Text("9876543210") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("otp_phone_input"),
            )

            OutlinedButton(
                onClick = {
                    errorMessage = null
                    statusMessage = null
                    val normalized = PhoneUtils.normalizePhone(phone)
                    if (normalized.isEmpty()) {
                        errorMessage = "Enter a valid 10-digit mobile number."
                        return@OutlinedButton
                    }
                    isSending = true
                    sendPhoneVerificationOtp(
                        context = context,
                        phoneRaw = normalized,
                        onCodeSent = { vid, _ ->
                            isSending = false
                            verificationId = vid
                            statusMessage = "SMS OTP sent to ${PhoneUtils.formatDisplay(normalized)}. Enter the 6-digit code below."
                        },
                        onAutoVerified = { credential ->
                            scope.launch {
                                try {
                                    val user = Firebase.auth.currentUser
                                    if (user != null) {
                                        user.linkWithCredential(credential).await()
                                    } else {
                                        Firebase.auth.signInWithCredential(credential).await()
                                    }
                                    isSending = false
                                    statusMessage = "Mobile number verified automatically!"
                                    onVerified(normalized)
                                } catch (e: Exception) {
                                    isSending = false
                                    errorMessage = e.localizedMessage ?: "Auto-verification failed."
                                }
                            }
                        },
                        onError = { msg ->
                            isSending = false
                            errorMessage = msg
                        },
                    )
                },
                enabled = !isSending && !isVerifying,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("send_phone_otp_button"),
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sending OTP…")
                } else {
                    Text(if (verificationId == null) "Send +91 SMS OTP" else "Resend SMS OTP")
                }
            }

            if (verificationId != null) {
                OutlinedTextField(
                    value = smsCode,
                    onValueChange = { smsCode = it.filter { ch -> ch.isDigit() }.take(6); errorMessage = null },
                    label = { Text("6-digit SMS OTP Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("otp_code_input"),
                )
                Button(
                    onClick = {
                        val vid = verificationId ?: return@Button
                        val normalized = PhoneUtils.normalizePhone(phone)
                        isVerifying = true
                        errorMessage = null
                        scope.launch {
                            val result = linkOrSignInWithPhoneOtp(vid, smsCode)
                            isVerifying = false
                            result.onSuccess {
                                statusMessage = "Phone verified via Firebase Auth!"
                                onVerified(normalized)
                            }.onFailure { err ->
                                errorMessage = err.message ?: "OTP verification failed."
                            }
                        }
                    },
                    enabled = !isVerifying && smsCode.length == 6,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_phone_otp_button"),
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify OTP", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (statusMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = statusMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    )
                }
            }
        }
    }
}
