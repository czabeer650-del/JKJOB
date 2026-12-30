package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JobPortalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(
        uid: String,
        displayName: String?,
        email: String?,
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
                    ?: email?.substringBefore("@")?.take(100)
                    ?: "JK JOB Member"
                val safeEmail = (email ?: "").trim().take(120)
                if (safeEmail.length < 3) return Result.success(Unit)
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to safeName,
                    "email" to safeEmail,
                    "phone" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(uid: String): Boolean {
        val user = auth.currentUser ?: return false
        if (user.uid != uid) return false
        if (user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified) {
            return true
        }
        val path = "admins/$uid"
        return try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .logFirestoreErrors(uid, OperationType.GET, "users/$uid")

    suspend fun updateProfile(uid: String, fullName: String, phoneRaw: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            check(requireUserId() == uid) { "Signed-in user mismatch." }
            val cleanName = fullName.trim()
            require(cleanName.length in 1..100) { "Full name must be between 1 and 100 characters." }
            val cleanPhone = if (phoneRaw.isBlank()) {
                ""
            } else {
                PhoneUtils.normalizePhone(phoneRaw).also {
                    require(it.length in 10..15) { "Enter a valid 10-digit mobile number." }
                }
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "fullName" to cleanName,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeVerifiedJobs(uid: String): Flow<List<JobPosting>> =
        db.collection("jobs")
            .whereEqualTo("status", JobStatus.VERIFIED.value)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobPosting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "jobs")

    fun observeMySubmittedJobs(uid: String): Flow<List<JobPosting>> =
        db.collection("jobs")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobPosting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "jobs")

    fun observePendingJobs(uid: String): Flow<List<JobPosting>> =
        db.collection("jobs")
            .whereEqualTo("status", JobStatus.PENDING.value)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobPosting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "jobs")

    fun observeRejectedJobs(uid: String): Flow<List<JobPosting>> =
        db.collection("jobs")
            .whereEqualTo("status", JobStatus.REJECTED.value)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobPosting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "jobs")

    fun observeSavedJobIds(uid: String): Flow<Set<String>> =
        db.collection("users").document(uid).collection("savedJobs")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.map { it.id }.toSet()
            }
            .logFirestoreErrors(uid, OperationType.LIST, "users/$uid/savedJobs")

    suspend fun toggleSaveJob(uid: String, jobId: String, currentlySaved: Boolean): Result<Unit> {
        val path = "users/$uid/savedJobs/$jobId"
        return try {
            check(requireUserId() == uid) { "Signed-in user mismatch." }
            require(jobId.isNotBlank()) { "Invalid job ID." }
            val docRef = db.collection("users").document(uid).collection("savedJobs").document(jobId)
            if (currentlySaved) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "jobId" to jobId,
                        "savedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitJob(
        uid: String,
        title: String,
        company: String,
        location: String,
        phoneRaw: String,
        salary: String,
        jobType: JobType,
        description: String,
        confirmedReal: Boolean,
        publishImmediatelyAsAdmin: Boolean = false,
    ): Result<Unit> {
        var docPath = "jobs"
        return try {
            check(requireUserId() == uid) { "Signed-in user mismatch." }
            val cleanTitle = title.trim()
            val cleanCompany = company.trim()
            val cleanLocation = location.trim()
            val normalizedPhone = PhoneUtils.normalizePhone(phoneRaw)
            val cleanSalary = salary.trim().take(60)
            val cleanDesc = description.trim().take(1000)

            require(cleanTitle.length in 2..100) { "Job title must be 2–100 characters." }
            require(cleanCompany.length in 2..100) { "Company name must be 2–100 characters." }
            require(cleanLocation.length in 2..120) { "Location must be 2–120 characters." }
            require(normalizedPhone.length in 10..15) { "Enter a valid 10-digit WhatsApp number." }
            require(confirmedReal) { "Please confirm this job is genuine with zero fees." }

            val docRef = db.collection("jobs").document()
            docPath = docRef.path
            val status = if (publishImmediatelyAsAdmin) JobStatus.VERIFIED.value else JobStatus.PENDING.value
            val payload = mapOf(
                "ownerId" to uid,
                "title" to cleanTitle,
                "company" to cleanCompany,
                "location" to cleanLocation,
                "phone" to normalizedPhone,
                "salary" to cleanSalary,
                "jobType" to jobType.label,
                "description" to cleanDesc,
                "confirmedReal" to true,
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJobStatus(jobId: String, newStatus: JobStatus): Result<Unit> {
        val path = "jobs/$jobId"
        return try {
            requireUserId()
            require(jobId.isNotBlank()) { "Job ID cannot be blank." }
            db.collection("jobs").document(jobId).update(
                mapOf(
                    "status" to newStatus.value,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteJob(jobId: String): Result<Unit> {
        val path = "jobs/$jobId"
        return try {
            requireUserId()
            require(jobId.isNotBlank()) { "Job ID cannot be blank." }
            db.collection("jobs").document(jobId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterVerifiedJobs(uid: String): Result<Unit> {
        val starterJobs = listOf(
            StarterJob(
                title = "Packing Executive",
                company = "Mumbai Logistics Hub",
                location = "Mumbai",
                phone = "919876543210",
                salary = "₹15,000 - ₹18,000/mo",
                jobType = JobType.PACKING_WAREHOUSE,
                description = "Order packing, labeling, and dispatch coordination. Day shift."
            ),
            StarterJob(
                title = "Night Security Guard",
                company = "H.K Security",
                location = "Malad, Mumbai",
                phone = "919876543211",
                salary = "₹14,000 - ₹17,000/mo",
                jobType = JobType.SECURITY,
                description = "Gate monitoring, visitor logbook, and night patrolling."
            ),
        )
        return try {
            check(requireUserId() == uid) { "Signed-in user mismatch." }
            for (item in starterJobs) {
                val res = submitJob(
                    uid = uid,
                    title = item.title,
                    company = item.company,
                    location = item.location,
                    phoneRaw = item.phone,
                    salary = item.salary,
                    jobType = item.jobType,
                    description = item.description,
                    confirmedReal = true,
                    publishImmediatelyAsAdmin = true,
                )
                if (res.isFailure) return res
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "jobs")
            Result.failure(e)
        }
    }

    fun observeMyApplications(uid: String): Flow<List<JobApplication>> =
        db.collection("applications")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JobApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "applications")

    suspend fun submitApplication(
        uid: String,
        job: JobPosting,
        applicantName: String,
        applicantPhoneRaw: String,
        note: String,
    ): Result<Unit> {
        var docPath = "applications"
        return try {
            check(requireUserId() == uid) { "Signed-in user mismatch." }
            val cleanName = applicantName.trim()
            val normalizedApplicantPhone = PhoneUtils.normalizePhone(applicantPhoneRaw)
            val normalizedEmployerPhone = PhoneUtils.normalizePhone(job.phone)
            val cleanNote = note.trim().take(500)

            require(job.id.isNotBlank()) { "Invalid job reference." }
            require(cleanName.length in 2..100) { "Enter your full name (2–100 characters)." }
            require(normalizedApplicantPhone.length in 10..15) { "Enter a valid 10-digit mobile number." }
            require(normalizedEmployerPhone.length in 10..15) { "Employer contact number is unavailable." }

            val docRef = db.collection("applications").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "jobId" to job.id,
                "jobTitle" to job.title.take(100),
                "company" to job.company.take(100),
                "employerPhone" to normalizedEmployerPhone,
                "applicantName" to cleanName,
                "applicantPhone" to normalizedApplicantPhone,
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteApplication(applicationId: String): Result<Unit> {
        val path = "applications/$applicationId"
        return try {
            requireUserId()
            require(applicationId.isNotBlank()) { "Invalid application ID." }
            db.collection("applications").document(applicationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private data class StarterJob(
        val title: String,
        val company: String,
        val location: String,
        val phone: String,
        val salary: String,
        val jobType: JobType,
        val description: String,
    )
}
