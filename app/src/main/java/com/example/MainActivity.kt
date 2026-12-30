package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.JobPortalRepository
import com.example.data.JobPosting
import com.example.data.PhoneUtils
import com.example.data.UiState
import com.example.data.signOutUser
import com.example.ui.JobPortalViewModel
import com.example.ui.components.ApplyJobBottomSheet
import com.example.ui.components.PostJobBottomSheet
import com.example.ui.screens.AccountAdminScreen
import com.example.ui.screens.ApplicationsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.JobsFeedScreen
import com.example.ui.theme.JkJobTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JkJobTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    JkJobRoot()
                }
            }
        }
    }
}

private enum class PortalTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    JOBS(R.string.nav_jobs, Icons.Rounded.Work, Icons.Outlined.WorkOutline, "nav_tab_jobs"),
    SAVED(R.string.nav_saved, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "nav_tab_saved"),
    APPLIED(R.string.nav_applications, Icons.Rounded.AssignmentTurnedIn, Icons.Outlined.Assignment, "nav_tab_applied"),
    ACCOUNT(R.string.nav_account, Icons.Rounded.VerifiedUser, Icons.Outlined.VerifiedUser, "nav_tab_account"),
}

@Composable
private fun JkJobRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        val uid = user.uid
        key(uid) {
            val portalViewModel: JobPortalViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        JobPortalViewModel(
                            repository = JobPortalRepository(db),
                            currentUserId = uid,
                            userDisplayName = user.displayName,
                            userEmail = user.email,
                        )
                    }
                }
            )
            PortalShell(
                viewModel = portalViewModel,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
            )
        }
    }
}

@Composable
private fun PortalShell(
    viewModel: JobPortalViewModel,
    userEmail: String,
    userDisplayName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(PortalTab.JOBS) }
    var showPostSheet by remember { mutableStateOf(false) }
    var applyingJob by remember { mutableStateOf<JobPosting?>(null) }

    val verifiedJobsState by viewModel.verifiedJobsState.collectAsStateWithLifecycle()
    val filteredJobs by viewModel.filteredVerifiedJobs.collectAsStateWithLifecycle()
    val savedJobsList by viewModel.savedJobsListState.collectAsStateWithLifecycle()
    val savedJobIds by viewModel.savedJobIds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedType by viewModel.selectedType.collectAsStateWithLifecycle()
    val savedOnlyOnFeed by viewModel.savedOnlyOnFeed.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val mySubmittedJobs by viewModel.mySubmittedJobsState.collectAsStateWithLifecycle()
    val pendingJobs by viewModel.pendingJobsState.collectAsStateWithLifecycle()
    val rejectedJobs by viewModel.rejectedJobsState.collectAsStateWithLifecycle()
    val applicationsState by viewModel.applicationsState.collectAsStateWithLifecycle()
    val isAdminCapable by viewModel.isAdminCapable.collectAsStateWithLifecycle()
    val adminModeEnabled by viewModel.adminModeEnabled.collectAsStateWithLifecycle()
    val adminPinUnlocked by viewModel.adminPinUnlocked.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val pendingCount = (pendingJobs as? UiState.Success)?.data?.size ?: 0
    val profile = (profileState as? UiState.Success)?.data

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (activeTab != PortalTab.JOBS) {
        BackHandler { activeTab = PortalTab.JOBS }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (activeTab == PortalTab.JOBS || activeTab == PortalTab.SAVED) {
                    ExtendedFloatingActionButton(
                        onClick = { showPostSheet = true },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.submit_job_cta)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_post_job"),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        PortalTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val showBadge = tab == PortalTab.ACCOUNT && isAdminCapable && adminModeEnabled && adminPinUnlocked && pendingCount > 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    if (showBadge) {
                                        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        PortalTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val showBadge = tab == PortalTab.ACCOUNT && isAdminCapable && adminModeEnabled && adminPinUnlocked && pendingCount > 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    if (showBadge) {
                                        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Crossfade(
                        targetState = activeTab,
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                        label = "portal_tab_transition",
                    ) { tab ->
                        when (tab) {
                            PortalTab.JOBS -> JobsFeedScreen(
                                jobsState = filteredJobs,
                                savedJobIds = savedJobIds,
                                searchQuery = searchQuery,
                                selectedType = selectedType,
                                savedOnlyOnFeed = savedOnlyOnFeed,
                                isSavedTab = false,
                                isAdminMode = isAdminCapable && adminModeEnabled && adminPinUnlocked,
                                isBusy = isBusy,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectType = viewModel::selectJobType,
                                onToggleSavedOnly = viewModel::toggleSavedOnlyOnFeed,
                                onToggleSave = viewModel::toggleSaveJob,
                                onApplyClick = { applyingJob = it },
                                onPostJobClick = { showPostSheet = true },
                                onSeedStarterJobs = viewModel::seedStarterJobs,
                            )

                            PortalTab.SAVED -> JobsFeedScreen(
                                jobsState = savedJobsList,
                                savedJobIds = savedJobIds,
                                searchQuery = "",
                                selectedType = null,
                                savedOnlyOnFeed = false,
                                isSavedTab = true,
                                isAdminMode = false,
                                isBusy = isBusy,
                                onSearchChange = {},
                                onSelectType = {},
                                onToggleSavedOnly = {},
                                onToggleSave = viewModel::toggleSaveJob,
                                onApplyClick = { applyingJob = it },
                                onPostJobClick = { showPostSheet = true },
                                onSeedStarterJobs = {},
                            )

                            PortalTab.APPLIED -> ApplicationsScreen(
                                applicationsState = applicationsState,
                                onOpenWhatsApp = { app ->
                                    val opened = PhoneUtils.launchWhatsAppApply(
                                        context = context,
                                        employerPhone = app.employerPhone,
                                        jobTitle = app.jobTitle,
                                        company = app.company,
                                        applicantName = app.applicantName,
                                        applicantPhone = app.applicantPhone,
                                        note = app.note,
                                    )
                                    if (!opened) {
                                        viewModel.showMessage("WhatsApp or browser not available to open link.")
                                    }
                                },
                                onDeleteApplication = viewModel::deleteApplication,
                            )

                            PortalTab.ACCOUNT -> AccountAdminScreen(
                                userEmail = userEmail,
                                profileState = profileState,
                                mySubmittedJobsState = mySubmittedJobs,
                                pendingJobsState = pendingJobs,
                                verifiedJobsState = verifiedJobsState,
                                rejectedJobsState = rejectedJobs,
                                isAdminCapable = isAdminCapable,
                                adminModeEnabled = adminModeEnabled,
                                adminPinUnlocked = adminPinUnlocked,
                                isBusy = isBusy,
                                onSaveProfile = viewModel::saveProfile,
                                onToggleAdminMode = viewModel::toggleAdminMode,
                                onUnlockAdminPin = viewModel::unlockAdminPin,
                                onModerateJob = viewModel::moderateJob,
                                onDeleteJob = viewModel::deleteJob,
                                onSeedStarterJobs = viewModel::seedStarterJobs,
                                onSignOut = {
                                    signOutUser(credentialManager = credentialManager, scope = scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPostSheet) {
        PostJobBottomSheet(
            isAdminPublishingMode = isAdminCapable && adminModeEnabled && adminPinUnlocked,
            defaultPhone = profile?.phone.orEmpty(),
            existingJobs = viewModel.existingJobsForDedup(),
            isBusy = isBusy,
            onDismiss = { showPostSheet = false },
            onSubmit = { title, company, location, phone, salary, jobType, desc, confirmed, publishNow ->
                viewModel.submitJob(
                    title = title,
                    company = company,
                    location = location,
                    phone = phone,
                    salary = salary,
                    jobType = jobType,
                    description = desc,
                    confirmedReal = confirmed,
                    publishImmediately = publishNow,
                    onSuccess = { showPostSheet = false },
                )
            },
        )
    }

    val targetJob = applyingJob
    if (targetJob != null) {
        ApplyJobBottomSheet(
            job = targetJob,
            defaultName = profile?.fullName?.ifBlank { userDisplayName } ?: userDisplayName,
            defaultPhone = profile?.phone.orEmpty(),
            alreadyApplied = viewModel.hasAppliedToJob(targetJob.id),
            isBusy = isBusy,
            onDismiss = { applyingJob = null },
            onSubmitApply = { name, phone, note ->
                viewModel.submitApplication(
                    job = targetJob,
                    applicantName = name,
                    applicantPhone = phone,
                    note = note,
                    onSaved = {
                        applyingJob = null
                        val opened = PhoneUtils.launchWhatsAppApply(
                            context = context,
                            employerPhone = targetJob.phone,
                            jobTitle = targetJob.title,
                            company = targetJob.company,
                            applicantName = name,
                            applicantPhone = phone,
                            note = note,
                        )
                        if (!opened) {
                            viewModel.showMessage("Saved! Install WhatsApp or browser to message HR directly.")
                        }
                    },
                )
            },
        )
    }
}
