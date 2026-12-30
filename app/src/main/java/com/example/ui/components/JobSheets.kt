package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JobPosting
import com.example.data.JobSafetyValidator
import com.example.data.JobType
import com.example.data.PhoneUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostJobBottomSheet(
    isAdminPublishingMode: Boolean,
    defaultPhone: String,
    existingJobs: List<JobPosting>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        company: String,
        location: String,
        phone: String,
        salary: String,
        jobType: JobType,
        description: String,
        confirmedReal: Boolean,
        publishImmediately: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(defaultPhone.removePrefix("91").take(10)) }
    var salary by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(JobType.FULL_TIME) }
    var description by remember { mutableStateOf("") }
    var confirmedReal by remember { mutableStateOf(false) }
    var publishImmediately by remember { mutableStateOf(isAdminPublishingMode) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val suspiciousMatches by remember(title, company, description) {
        derivedStateOf { JobSafetyValidator.findSuspiciousKeywords(title, company, description) }
    }
    val isDuplicate by remember(title, company, location, existingJobs) {
        derivedStateOf {
            title.trim().length >= 2 && company.trim().length >= 2 && location.trim().length >= 2 &&
                JobSafetyValidator.isDuplicateJob(title, company, location, existingJobs)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Submit Job to JK JOB",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SectionNotice(
                text = if (isAdminPublishingMode && publishImmediately) {
                    "Admin Mode is active: this job will be published directly as Verified."
                } else {
                    "Jobs stay Pending until Admin approves. Duplicates & fee keywords are automatically blocked."
                }
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(100); errorText = null },
                label = { Text("Job Title *") },
                placeholder = { Text("e.g. Warehouse Packer") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("post_job_title_input"),
            )
            OutlinedTextField(
                value = company,
                onValueChange = { company = it.take(100); errorText = null },
                label = { Text("Company Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("post_job_company_input"),
            )
            OutlinedTextField(
                value = location,
                onValueChange = { location = it.take(120); errorText = null },
                label = { Text("Location / Area *") },
                placeholder = { Text("e.g. Malad, Mumbai") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("post_job_location_input"),
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(15); errorText = null },
                label = { Text("HR / Poster WhatsApp Number *") },
                placeholder = { Text("10-digit mobile (normalized to 91...)") },
                supportingText = {
                    val normalized = PhoneUtils.normalizePhone(phone)
                    if (normalized.isNotEmpty()) {
                        Text("Will save as +$normalized")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("post_job_phone_input"),
            )
            OutlinedTextField(
                value = salary,
                onValueChange = { salary = it.take(60) },
                label = { Text("Salary Range (optional)") },
                placeholder = { Text("e.g. ₹16,000 - ₹20,000/mo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("post_job_salary_input"),
            )

            Text(
                text = "Job Category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                JobType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.label) },
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000); errorText = null },
                label = { Text("Shift timing, duties & requirements") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("post_job_desc_input"),
            )

            if (isDuplicate) {
                WarningBanner(
                    text = "Duplicate detected: this exact job title, company, and location already exists on JK JOB.",
                    tag = "duplicate_job_warning",
                )
            }

            if (suspiciousMatches.isNotEmpty()) {
                WarningBanner(
                    text = "Blocked fee/suspicious keyword detected: \"${suspiciousMatches.joinToString("\", \"")}\". Remove fee-related wording to continue.",
                    tag = "suspicious_keyword_warning",
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { confirmedReal = !confirmedReal; errorText = null },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = confirmedReal,
                    onCheckedChange = { confirmedReal = it; errorText = null },
                    modifier = Modifier.testTag("post_job_confirm_checkbox"),
                )
                Text(
                    text = stringResource(R.string.confirm_genuine_job),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (isAdminPublishingMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { publishImmediately = !publishImmediately },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = publishImmediately,
                        onCheckedChange = { publishImmediately = it },
                    )
                    Text(
                        text = "Publish immediately as Verified (Admin)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            title.trim().length < 2 -> errorText = "Enter a valid job title (min 2 chars)."
                            company.trim().length < 2 -> errorText = "Enter a valid company name."
                            location.trim().length < 2 -> errorText = "Enter a valid location."
                            PhoneUtils.normalizePhone(phone).isEmpty() -> errorText = "Enter a valid 10-digit WhatsApp number."
                            isDuplicate -> errorText = "This job already exists (duplicate title + company + location)."
                            suspiciousMatches.isNotEmpty() -> errorText = "Remove suspicious/fee keywords before submitting."
                            !confirmedReal -> errorText = "Please confirm this job has zero registration fee."
                            else -> onSubmit(
                                title, company, location, phone, salary, selectedType, description,
                                confirmedReal, publishImmediately
                            )
                        }
                    },
                    enabled = !isBusy && !isDuplicate && suspiciousMatches.isEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1.5f).height(48.dp).testTag("submit_job_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAdminPublishingMode && publishImmediately) "Publish Verified" else "Send for Review",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyJobBottomSheet(
    job: JobPosting,
    defaultName: String,
    defaultPhone: String,
    alreadyApplied: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmitApply: (name: String, phone: String, note: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf(defaultPhone.removePrefix("91").take(10)) }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = job.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${job.company} • ${job.location}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (alreadyApplied) {
                WarningBanner(
                    text = "You already applied to this job earlier. Submitting again will save a follow-up record and reopen WhatsApp.",
                    tag = "already_applied_banner",
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100); errorText = null },
                label = { Text("Your Full Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("apply_name_input"),
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(15); errorText = null },
                label = { Text("Your Mobile / WhatsApp Number *") },
                placeholder = { Text("10-digit mobile number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("apply_phone_input"),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(500) },
                label = { Text("Short note (experience, shift preference…)") },
                minLines = 3,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("apply_note_input"),
            )

            if (errorText != null) {
                Text(
                    text = errorText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            name.trim().length < 2 -> errorText = "Enter your full name."
                            PhoneUtils.normalizePhone(phone).isEmpty() -> errorText = "Enter a valid 10-digit mobile number."
                            else -> onSubmitApply(name, phone, note)
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1.6f).height(48.dp).testTag("submit_apply_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send on WhatsApp", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WarningBanner(text: String, tag: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}
