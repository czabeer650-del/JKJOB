package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JobApplication
import com.example.data.JobPortalRepository
import com.example.data.JobPosting
import com.example.data.JobSafetyValidator
import com.example.data.JobStatus
import com.example.data.JobType
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JobPortalViewModel(
    private val repository: JobPortalRepository,
    val currentUserId: String,
    private val userDisplayName: String?,
    private val userEmail: String?,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedType = MutableStateFlow<JobType?>(null)
    val selectedType: StateFlow<JobType?> = _selectedType.asStateFlow()

    private val _savedOnlyOnFeed = MutableStateFlow(false)
    val savedOnlyOnFeed: StateFlow<Boolean> = _savedOnlyOnFeed.asStateFlow()

    private val _isAdminCapable = MutableStateFlow(false)
    val isAdminCapable: StateFlow<Boolean> = _isAdminCapable.asStateFlow()

    private val _adminModeEnabled = MutableStateFlow(false)
    val adminModeEnabled: StateFlow<Boolean> = _adminModeEnabled.asStateFlow()

    private val _adminPinUnlocked = MutableStateFlow(false)
    val adminPinUnlocked: StateFlow<Boolean> = _adminPinUnlocked.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId)
            .toUiState("Failed to load profile")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val verifiedJobsState: StateFlow<UiState<List<JobPosting>>> =
        repository.observeVerifiedJobs(currentUserId)
            .toUiState("Failed to load verified jobs")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val mySubmittedJobsState: StateFlow<UiState<List<JobPosting>>> =
        repository.observeMySubmittedJobs(currentUserId)
            .toUiState("Failed to load your submitted jobs")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val savedJobIds: StateFlow<Set<String>> =
        repository.observeSavedJobIds(currentUserId)
            .catch { error ->
                val firestoreError = error.unwrapFirestoreException()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing saved jobs", firestoreError ?: error)
                emit(emptySet())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val applicationsState: StateFlow<UiState<List<JobApplication>>> =
        repository.observeMyApplications(currentUserId)
            .toUiState("Failed to load applications")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val pendingJobsState: StateFlow<UiState<List<JobPosting>>> =
        _isAdminCapable.flatMapLatest { isAdmin ->
            if (!isAdmin) {
                flowOf<UiState<List<JobPosting>>>(UiState.Success(emptyList()))
            } else {
                repository.observePendingJobs(currentUserId)
                    .toUiState("Failed to load pending approvals")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val rejectedJobsState: StateFlow<UiState<List<JobPosting>>> =
        _isAdminCapable.flatMapLatest { isAdmin ->
            if (!isAdmin) {
                flowOf<UiState<List<JobPosting>>>(UiState.Success(emptyList()))
            } else {
                repository.observeRejectedJobs(currentUserId)
                    .toUiState("Failed to load rejected jobs")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val filteredVerifiedJobs: StateFlow<UiState<List<JobPosting>>> =
        combine(
            verifiedJobsState,
            _searchQuery,
            _selectedType,
            _savedOnlyOnFeed,
            savedJobIds,
        ) { state, query, type, savedOnly, savedIds ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> state
                is UiState.Success -> {
                    val q = query.trim().lowercase()
                    val filtered = state.data.filter { job ->
                        val matchesSaved = !savedOnly || job.id in savedIds
                        val matchesType = type == null || job.jobType.equals(type.label, ignoreCase = true)
                        val matchesQuery = q.isEmpty() ||
                            job.title.lowercase().contains(q) ||
                            job.company.lowercase().contains(q) ||
                            job.location.lowercase().contains(q) ||
                            job.description.lowercase().contains(q) ||
                            job.phone.contains(q)
                        matchesSaved && matchesType && matchesQuery
                    }
                    UiState.Success(filtered)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val savedJobsListState: StateFlow<UiState<List<JobPosting>>> =
        combine(verifiedJobsState, savedJobIds) { state, savedIds ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> state
                is UiState.Success -> UiState.Success(state.data.filter { it.id in savedIds })
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userDisplayName, userEmail)
            val admin = repository.checkIsAdmin(currentUserId)
            _isAdminCapable.value = admin
            if (admin) {
                _adminModeEnabled.value = true
                _adminPinUnlocked.value = true
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectJobType(type: JobType?) {
        _selectedType.value = if (_selectedType.value == type) null else type
    }

    fun toggleSavedOnlyOnFeed() {
        _savedOnlyOnFeed.value = !_savedOnlyOnFeed.value
    }

    fun toggleAdminMode() {
        if (!_isAdminCapable.value) return
        val next = !_adminModeEnabled.value
        _adminModeEnabled.value = next
        if (!next) {
            _adminPinUnlocked.value = false
        }
    }

    fun unlockAdminPin(pin: String): Boolean {
        if (!_isAdminCapable.value) return false
        return if (pin.trim() == ADMIN_UI_PIN) {
            _adminPinUnlocked.value = true
            _adminModeEnabled.value = true
            _messages.tryEmit("Admin panel unlocked")
            true
        } else {
            false
        }
    }

    fun toggleSaveJob(jobId: String) {
        val currentlySaved = jobId in savedJobIds.value
        viewModelScope.launch {
            val result = repository.toggleSaveJob(currentUserId, jobId, currentlySaved)
            result.onSuccess {
                _messages.tryEmit(if (currentlySaved) "Removed from saved jobs" else "Job saved to bookmarks")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not update bookmark")
            }
        }
    }

    fun saveProfile(fullName: String, phone: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateProfile(currentUserId, fullName, phone)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Profile updated")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to update profile")
            }
        }
    }

    fun existingJobsForDedup(): List<JobPosting> {
        val verified = (verifiedJobsState.value as? UiState.Success)?.data.orEmpty()
        val mine = (mySubmittedJobsState.value as? UiState.Success)?.data.orEmpty()
        val pending = (pendingJobsState.value as? UiState.Success)?.data.orEmpty()
        return (verified + mine + pending).distinctBy { it.id.ifBlank { "${it.title}|${it.company}|${it.location}" } }
    }

    fun hasAppliedToJob(jobId: String): Boolean =
        (applicationsState.value as? UiState.Success)?.data?.any { it.jobId == jobId } == true

    fun submitJob(
        title: String,
        company: String,
        location: String,
        phone: String,
        salary: String,
        jobType: JobType,
        description: String,
        confirmedReal: Boolean,
        publishImmediately: Boolean,
        onSuccess: () -> Unit,
    ) {
        val suspicious = JobSafetyValidator.findSuspiciousKeywords(title, company, description)
        if (suspicious.isNotEmpty()) {
            _messages.tryEmit("Blocked suspicious/fee keyword: \"${suspicious.first()}\"")
            return
        }
        if (JobSafetyValidator.isDuplicateJob(title, company, location, existingJobsForDedup())) {
            _messages.tryEmit("Duplicate job blocked: this role already exists for the same company and location.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val asAdminVerified =
                publishImmediately && _isAdminCapable.value && _adminModeEnabled.value && _adminPinUnlocked.value
            val result = repository.submitJob(
                uid = currentUserId,
                title = title,
                company = company,
                location = location,
                phoneRaw = phone,
                salary = salary,
                jobType = jobType,
                description = description,
                confirmedReal = confirmedReal,
                publishImmediatelyAsAdmin = asAdminVerified,
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit(
                    if (asAdminVerified) "Job published directly to verified board"
                    else "Job submitted! Pending admin verification"
                )
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not submit job")
            }
        }
    }

    fun moderateJob(jobId: String, status: JobStatus) {
        if (!_isAdminCapable.value || !_adminPinUnlocked.value) {
            _messages.tryEmit("Admin verification required to moderate jobs.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateJobStatus(jobId, status)
            _isBusy.value = false
            result.onSuccess {
                val msg = when (status) {
                    JobStatus.VERIFIED -> "Job approved & live on JK JOB"
                    JobStatus.REJECTED -> "Job rejected"
                    JobStatus.PENDING -> "Job moved back to pending"
                }
                _messages.tryEmit(msg)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to update job status")
            }
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteJob(jobId)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Job removed")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to delete job")
            }
        }
    }

    fun seedStarterJobs() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedStarterVerifiedJobs(currentUserId)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Starter verified jobs added")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not add starter jobs")
            }
        }
    }

    fun submitApplication(
        job: JobPosting,
        applicantName: String,
        applicantPhone: String,
        note: String,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitApplication(
                uid = currentUserId,
                job = job,
                applicantName = applicantName,
                applicantPhoneRaw = applicantPhone,
                note = note,
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Application saved! Opening WhatsApp…")
                onSaved()
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to submit application")
            }
        }
    }

    fun deleteApplication(applicationId: String) {
        viewModelScope.launch {
            val result = repository.deleteApplication(applicationId)
            result.onSuccess {
                _messages.tryEmit("Application removed")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to delete application")
            }
        }
    }

    fun showMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun Throwable.unwrapFirestoreException(): FirebaseFirestoreException? =
        generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun <T> Flow<T>.toUiState(defaultError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreException()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, defaultError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: defaultError))
            }

    private companion object {
        const val TAG = "JobPortalVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val ADMIN_UI_PIN = "1234"
    }
}
