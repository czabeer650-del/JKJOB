package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JobPosting
import com.example.data.JobStatus
import com.example.data.PhoneUtils
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.CategoryBadge
import com.example.ui.components.PhoneOtpVerificationCard
import com.example.ui.components.StatusBadge

@Composable
fun AccountAdminScreen(
    userEmail: String,
    profileState: UiState<UserProfile?>,
    mySubmittedJobsState: UiState<List<JobPosting>>,
    pendingJobsState: UiState<List<JobPosting>>,
    verifiedJobsState: UiState<List<JobPosting>>,
    rejectedJobsState: UiState<List<JobPosting>>,
    isAdminCapable: Boolean,
    adminModeEnabled: Boolean,
    adminPinUnlocked: Boolean,
    isBusy: Boolean,
    onSaveProfile: (fullName: String, phone: String) -> Unit,
    onToggleAdminMode: () -> Unit,
    onUnlockAdminPin: (String) -> Boolean,
    onModerateJob: (jobId: String, status: JobStatus) -> Unit,
    onDeleteJob: (jobId: String) -> Unit,
    onSeedStarterJobs: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = (profileState as? UiState.Success)?.data
    var fullName by remember(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phone by remember(profile?.phone) {
        mutableStateOf(profile?.phone.orEmpty().removePrefix("91").take(10))
    }
    var adminPinInput by remember { mutableStateOf("") }
    var adminPinError by remember { mutableStateOf<String?>(null) }
    var moderationFilter by remember { mutableStateOf(JobStatus.PENDING) }
    var showPhoneOtpCard by remember { mutableStateOf(false) }

    LaunchedEffect(profile?.userId) {
        if (profile != null) {
            fullName = profile.fullName
            phone = profile.phone.removePrefix("91").take(10)
        }
    }

    val pendingJobs = (pendingJobsState as? UiState.Success)?.data.orEmpty()
    val verifiedJobs = (verifiedJobsState as? UiState.Success)?.data.orEmpty()
    val rejectedJobs = (rejectedJobsState as? UiState.Success)?.data.orEmpty()
    val myJobs = (mySubmittedJobsState as? UiState.Success)?.data.orEmpty()

    val moderationList = when (moderationFilter) {
        JobStatus.PENDING -> pendingJobs
        JobStatus.VERIFIED -> verifiedJobs
        JobStatus.REJECTED -> rejectedJobs
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "profile_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val initials = (profile?.fullName?.firstOrNull() ?: userEmail.firstOrNull() ?: 'J')
                            .uppercaseChar()
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = profile?.fullName?.ifBlank { "JK JOB Member" } ?: "JK JOB Member",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = "Google verified",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it.take(100) },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(15) },
                        label = { Text("Mobile / WhatsApp Number (10 digits)") },
                        placeholder = { Text("e.g. 9876543210") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_phone_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onSaveProfile(fullName, phone) },
                            enabled = !isBusy && fullName.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_profile_button"),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Profile", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.height(48.dp).testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sign_out))
                        }
                    }

                    OutlinedButton(
                        onClick = { showPhoneOtpCard = !showPhoneOtpCard },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_account_phone_otp"),
                    ) {
                        Text(if (showPhoneOtpCard) "Hide SMS OTP Verification" else "Verify Mobile via +91 SMS OTP")
                    }

                    if (showPhoneOtpCard) {
                        PhoneOtpVerificationCard(
                            initialPhone = phone,
                            title = "Link & Verify Mobile (+91 SMS)",
                            subtitle = "Optional Firebase Phone Auth verification with reCAPTCHA.",
                            onVerified = { normalized ->
                                phone = normalized.removePrefix("91").take(10)
                                onSaveProfile(fullName.ifBlank { "JK JOB Member" }, normalized)
                            },
                        )
                    }
                }
            }
        }

        if (isAdminCapable) {
            item(key = "admin_toggle") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(26.dp),
                                )
                                Column {
                                    Text(
                                        text = "Admin Moderation Mode",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (adminPinUnlocked && adminModeEnabled) {
                                            "Unlocked • Server-verified admin"
                                        } else {
                                            "PIN-protected UI • Server-verified role"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = adminModeEnabled && adminPinUnlocked,
                                onCheckedChange = { onToggleAdminMode() },
                                modifier = Modifier.testTag("admin_mode_switch"),
                            )
                        }

                        if (!adminPinUnlocked) {
                            OutlinedTextField(
                                value = adminPinInput,
                                onValueChange = { adminPinInput = it.filter { ch -> ch.isDigit() }.take(6); adminPinError = null },
                                label = { Text("Enter Admin PIN to unlock (default: 1234)") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                singleLine = true,
                                isError = adminPinError != null,
                                modifier = Modifier.fillMaxWidth().testTag("admin_pin_input"),
                            )
                            if (adminPinError != null) {
                                Text(
                                    text = adminPinError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Button(
                                onClick = {
                                    if (onUnlockAdminPin(adminPinInput)) {
                                        adminPinInput = ""
                                        adminPinError = null
                                    } else {
                                        adminPinError = "Incorrect Admin PIN."
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("unlock_admin_pin_button"),
                            ) {
                                Text("Unlock Admin Panel", fontWeight = FontWeight.Bold)
                            }
                        } else if (adminModeEnabled) {
                            OutlinedButton(
                                onClick = onSeedStarterJobs,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_seed_jobs_button"),
                            ) {
                                Text("Add 2 Starter Verified Jobs (Mumbai & Malad)")
                            }
                        }
                    }
                }
            }

            if (adminModeEnabled && adminPinUnlocked) {
                item(key = "moderation_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Moderation Queue",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = moderationFilter == JobStatus.PENDING,
                                onClick = { moderationFilter = JobStatus.PENDING },
                                label = { Text("Pending (${pendingJobs.size})") },
                                modifier = Modifier.testTag("mod_filter_pending"),
                            )
                            FilterChip(
                                selected = moderationFilter == JobStatus.VERIFIED,
                                onClick = { moderationFilter = JobStatus.VERIFIED },
                                label = { Text("Verified (${verifiedJobs.size})") },
                                modifier = Modifier.testTag("mod_filter_verified"),
                            )
                            FilterChip(
                                selected = moderationFilter == JobStatus.REJECTED,
                                onClick = { moderationFilter = JobStatus.REJECTED },
                                label = { Text("Rejected (${rejectedJobs.size})") },
                                modifier = Modifier.testTag("mod_filter_rejected"),
                            )
                        }
                    }
                }

                if (moderationList.isEmpty()) {
                    item(key = "mod_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = "No ${moderationFilter.value} jobs right now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(items = moderationList, key = { "mod_${it.id}" }) { job ->
                        ModerationJobCard(
                            job = job,
                            isBusy = isBusy,
                            onApprove = { onModerateJob(job.id, JobStatus.VERIFIED) },
                            onReject = { onModerateJob(job.id, JobStatus.REJECTED) },
                            onDelete = { onDeleteJob(job.id) },
                        )
                    }
                }
            }
        }

        item(key = "my_jobs_header") {
            Text(
                text = "My Submitted Jobs (${myJobs.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (myJobs.isEmpty()) {
            item(key = "my_jobs_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "You haven't submitted any jobs yet. Tap Post Job on the Jobs tab to submit one for verification.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(items = myJobs, key = { "mine_${it.id}" }) { job ->
                MySubmittedJobCard(job = job, onDelete = { onDeleteJob(job.id) })
            }
        }
    }
}

@Composable
private fun ModerationJobCard(
    job: JobPosting,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit,
) {
    val currentStatus = JobStatus.fromValue(job.status)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("mod_job_card_${job.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryBadge(label = job.jobType)
                    StatusBadge(status = currentStatus)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("admin_delete_job_${job.id}"),
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete job",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(text = job.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${job.company} • ${job.location}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "HR WhatsApp: ${PhoneUtils.formatDisplay(job.phone)}" +
                    if (job.salary.isNotBlank()) " • ${job.salary}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (job.description.isNotBlank()) {
                Text(
                    text = job.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (currentStatus != JobStatus.VERIFIED) {
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_job_${job.id}"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve", fontWeight = FontWeight.Bold)
                    }
                }
                if (currentStatus != JobStatus.REJECTED) {
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_job_${job.id}"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reject")
                    }
                }
            }
        }
    }
}

@Composable
private fun MySubmittedJobCard(
    job: JobPosting,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusBadge(status = JobStatus.fromValue(job.status))
                Text(text = job.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "${job.company} • ${job.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_my_job_${job.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete submitted job",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
