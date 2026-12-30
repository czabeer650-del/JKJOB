package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val BOOTSTRAPPED_ADMIN_EMAIL = "czabeer650@gmail.com"

enum class JobType(val label: String) {
    FULL_TIME("Full-Time"),
    PART_TIME("Part-Time"),
    PACKING_WAREHOUSE("Packing / Warehouse"),
    SECURITY("Security"),
    REMOTE("Remote");

    companion object {
        fun fromLabel(raw: String): JobType =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) || it.name == raw } ?: FULL_TIME
    }
}

enum class JobStatus(val value: String) {
    PENDING("pending"),
    VERIFIED("verified"),
    REJECTED("rejected");

    companion object {
        fun fromValue(raw: String): JobStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobId: String = "",
    @ServerTimestamp val savedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JobPosting(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val company: String = "",
    val location: String = "",
    val phone: String = "",
    val salary: String = "",
    val jobType: String = JobType.FULL_TIME.label,
    val description: String = "",
    val confirmedReal: Boolean = false,
    val status: String = JobStatus.PENDING.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JobApplication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobId: String = "",
    val jobTitle: String = "",
    val company: String = "",
    val employerPhone: String = "",
    val applicantName: String = "",
    val applicantPhone: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
