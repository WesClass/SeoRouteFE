package com.example.seoroute.ui.screens

import com.example.seoroute.network.translatedText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seoroute.R
import com.example.seoroute.ui.components.TicketQrCamera
import com.example.seoroute.model.AttendeeCheckInItem
import com.example.seoroute.model.AuthRepository
import com.example.seoroute.model.OrganizerNavTab
import com.example.seoroute.model.OrganizerRepository
import com.example.seoroute.network.SeoRouteApiClient
import com.example.seoroute.ui.components.OrganizerBottomNavBar
import com.example.seoroute.ui.theme.SeoBackground
import com.example.seoroute.ui.theme.SeoBorder
import com.example.seoroute.ui.theme.SeoGreenBg
import com.example.seoroute.ui.theme.SeoGreenText
import com.example.seoroute.ui.theme.SeoPrimary
import com.example.seoroute.ui.theme.SeoPrimaryLight
import com.example.seoroute.ui.theme.SeoSurface
import com.example.seoroute.ui.theme.SeoTextMuted
import com.example.seoroute.ui.theme.SeoTextPrimary
import com.example.seoroute.ui.theme.SeoTextSecondary
import kotlinx.coroutines.launch

/**
 * 16_Attendee_management 1 screen implementation (Figma node 109:1152).
 * When accessed by a `ticketing` (gate staff) account, Organizer Studio tabs (Overview, Events, Profile)
 * are hidden so gate staff only manage assigned event check-ins and scan tickets.
 */
@Composable
fun AttendeeManagementScreen(
    eventTitle: String = "Future Seoul Meetup",
    selectedNavTab: OrganizerNavTab = OrganizerNavTab.PEOPLE,
    onNavTabSelected: (OrganizerNavTab) -> Unit,
    onBackClick: () -> Unit,
    onOpenScannerClick: (AttendeeCheckInItem?) -> Unit = {},
    onSignOutClick: () -> Unit = {},
    onLeftStaff: () -> Unit = {},
    isTicketingStaffOnly: Boolean = AuthRepository.currentUser.value?.isTicketingStaffOnly == true,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var confirmLeave by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var leaveError by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val assignedEvents = OrganizerRepository.getAvailableAssignedEvents()
    var selectedEventIdx by OrganizerRepository.selectedTicketingEventIndex
    val safeIdx = selectedEventIdx.coerceIn(0, (assignedEvents.size - 1).coerceAtLeast(0))
    val activeAssignedEvent = assignedEvents.getOrNull(safeIdx)
    val eventId = activeAssignedEvent?.id?.takeUnless { it.startsWith("org_") }
        ?.takeIf { !SeoRouteApiClient.accessToken.isNullOrBlank() }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(eventId, retry) {
        eventId?.let { OrganizerRepository.refreshTicketingManifestAndStats(it) }
    }
    val hasCurrentData = eventId != null && OrganizerRepository.attendanceEventId.value == eventId
    val displayedEventTitle = translatedText(activeAssignedEvent?.title?.ifBlank { eventTitle } ?: "No event selected")
    val allAttendees = if (hasCurrentData) OrganizerRepository.attendeesList else emptyList()
    val stats = OrganizerRepository.activeEventStats.value.takeIf { hasCurrentData }

    val filteredAttendees = if (searchQuery.isBlank()) {
        allAttendees
    } else {
        allAttendees.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    val percentCheckedIn = stats?.let {
        if (it.total > 0) ((it.checkedIn * 100L) / it.total).coerceIn(0L, 100L).toInt() else 0
    }
    val progressFraction = (percentCheckedIn ?: 0) / 100f

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SeoBackground,
        bottomBar = {
            if (!isTicketingStaffOnly) {
                OrganizerBottomNavBar(
                    selectedTab = selectedNavTab,
                    onTabSelected = onNavTabSelected
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            // Top Header: Back arrow (for Organizer) or Gate Staff badge + "Attendees" + Scan QR / Log out
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isTicketingStaffOnly) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_header_back),
                            contentDescription = "Back",
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onBackClick() }
                        )
                        Spacer(modifier = Modifier.width(15.dp))
                    }
                    Text(
                        text = "Attendees",
                        color = SeoTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 29.sp
                    )
                }

                if (isTicketingStaffOnly) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFEECEB))
                            .clickable {
                                AuthRepository.signOut()
                                onSignOutClick()
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Log out",
                            color = Color(0xFFD92D20),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Assigned Event Selector Banner (shows which event the gate/ticketing staff is responsible for)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = SeoSurface,
                border = BorderStroke(1.dp, SeoBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SeoGreenText)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ASSIGNED GATE EVENT",
                                color = SeoPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = displayedEventTitle,
                            color = SeoTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 18.sp
                        )
                        Text(
                            text = activeAssignedEvent?.let { "${it.dateLabel} · ${translatedText(it.venueName)} · Capacity ${it.capacityLimit}" }.orEmpty(),
                            color = SeoTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 14.sp
                        )
                    }

                    if (assignedEvents.size > 1) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SeoPrimaryLight)
                                .clickable {
                                    selectedEventIdx = (safeIdx + 1) % assignedEvents.size
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Switch Event (${safeIdx + 1}/${assignedEvents.size})",
                                color = SeoPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary action for the gate: open the QR scanner for the selected event
            AuthPrimaryButton(
                text = "Scan QR ticket",
                onClick = { if (eventId != null) onOpenScannerClick(null) },
                modifier = Modifier.alpha(if (eventId != null) 1f else 0.5f)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Dark Navy CHECK-IN PROGRESS Card (Figma node 109:1170)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(101.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF232954)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 19.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CHECK-IN PROGRESS",
                        color = Color(0xFFC9C9F5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 13.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = stats?.let { "${it.checkedIn} / ${it.total}" } ?: "—",
                            color = SeoSurface,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 32.sp
                        )
                        Text(
                            text = percentCheckedIn?.let { "$it% checked in" } ?: "Check-in totals unavailable",
                            color = SeoSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }

                    // Progress track (#474D7A) and amber fill (#F5AD52)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF474D7A))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFF5AD52))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Search Attendees input box (Figma node 109:1176, height 44dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = SeoSurface,
                border = BorderStroke(1.dp, SeoBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 17.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_search),
                        contentDescription = "Search",
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search attendees...",
                                color = SeoTextMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = SeoTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(SeoPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // "Confirmed attendees" header + "18 total"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Confirmed attendees",
                    color = SeoTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 21.sp
                )
                Text(
                    text = stats?.let { "${it.total} total" }.orEmpty(),
                    color = SeoTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Attendee Rows List (Figma nodes 109:1183..109:1221)
            Column(modifier = Modifier.fillMaxWidth()) {
                val error = OrganizerRepository.attendanceError.value.takeIf { hasCurrentData }
                when {
                    eventId == null -> Text("No event available for attendance.")
                    !hasCurrentData || OrganizerRepository.attendanceLoading.value -> Text("Loading attendance…")
                    error != null -> {
                        Text(error)
                        androidx.compose.material3.TextButton(onClick = { retry++ }) { Text("Retry") }
                    }
                    allAttendees.isEmpty() -> Text("No attendees yet.")
                    filteredAttendees.isEmpty() -> Text("No matching attendees.")
                    else -> Unit
                }
                filteredAttendees.forEachIndexed { index, attendee ->
                    AttendeeListRow(
                        attendee = attendee,
                        onRowClick = {
                            OrganizerRepository.lastScannedAttendee.value = attendee
                            onOpenScannerClick(attendee)
                        }
                    )
                    if (index < filteredAttendees.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 59.dp),
                            thickness = 1.dp,
                            color = SeoBorder
                        )
                    }
                }
            }

            // Organizers add gate staff without asking first, so staff can always step out.
            if (isTicketingStaffOnly) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Not part of this team? Leave staff role",
                    color = SeoTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable(enabled = !leaving) { confirmLeave = true }
                        .padding(8.dp)
                )
                leaveError?.let {
                    Text(
                        text = it,
                        color = Color(0xFFD92D20),
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { if (!leaving) confirmLeave = false },
            title = { Text("Leave staff role?") },
            text = {
                Text("You will stop being gate staff for this organizer and go back to a normal account. Only they can add you again.")
            },
            confirmButton = {
                TextButton(
                    enabled = !leaving,
                    onClick = {
                        leaving = true
                        leaveError = null
                        coroutineScope.launch {
                            AuthRepository.leaveOrganizer()
                                .onSuccess { onLeftStaff() }
                                .onFailure { leaveError = it.message ?: "Could not leave the staff role." }
                            leaving = false
                            confirmLeave = false
                        }
                    }
                ) { Text(if (leaving) "Leaving…" else "Leave") }
            },
            dismissButton = {
                TextButton(enabled = !leaving, onClick = { confirmLeave = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AttendeeListRow(
    attendee: AttendeeCheckInItem,
    onRowClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarBg = if (attendee.avatarColorIsWarm) Color(0xFFFFF0E8) else SeoPrimaryLight
    val avatarTextColor = if (attendee.avatarColorIsWarm) Color(0xFFFF745D) else SeoPrimary
    val statusColor = if (attendee.isCheckedIn) SeoGreenText else SeoTextSecondary
    val trailingIcon = if (attendee.isCheckedIn) R.drawable.ic_notif_check else R.drawable.ic_attendee_clock

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(70.dp)
            .clickable { onRowClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(avatarBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = attendee.initial,
                    color = avatarTextColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.width(13.dp))

            Column {
                Text(
                    text = attendee.name,
                    color = SeoTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = attendee.statusText,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 15.sp
                )
            }
        }

        Image(
            painter = painterResource(id = trailingIcon),
            contentDescription = attendee.statusText,
            modifier = Modifier
                .padding(end = 17.dp)
                .size(19.dp)
        )
    }
}

/**
 * Reads a guest's QR and submits it for online check-in.
 */
@Composable
fun CheckInScannerScreen(
    onBackClick: () -> Unit,
    onScanSuccess: (AttendeeCheckInItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val assignedEvent = OrganizerRepository.getAvailableAssignedEvents().takeIf { it.isNotEmpty() }
        ?.let { OrganizerRepository.getCurrentAssignedEvent() }
    val canScan = assignedEvent != null &&
        !assignedEvent.id.startsWith("org_") &&
        !SeoRouteApiClient.accessToken.isNullOrBlank()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF232954))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            // Top Header: White Back Arrow + "Scan tickets"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_header_back_white),
                    contentDescription = "Back",
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onBackClick() }
                )
                Spacer(modifier = Modifier.width(15.dp))
                Text(
                    text = "Scan tickets",
                    color = SeoSurface,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 28.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Align the guest’s QR code inside the frame.",
                color = Color(0xFFD1D1E7),
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Scanning for: ${translatedText(assignedEvent?.title ?: "No event selected")}",
                color = Color(0xFFC9C9F5),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 15.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Camera fills whatever height is left, so the layout scales with the screen.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF3E456B)),
                contentAlignment = Alignment.Center
            ) {
                val error = scanError
                when {
                    !canScan -> Text(
                        "Sign in and select an event available for check-in.",
                        modifier = Modifier.padding(20.dp),
                        color = SeoSurface,
                        textAlign = TextAlign.Center
                    )
                    isScanning -> Text("Validating ticket…", color = SeoSurface)
                    error != null -> Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(error, color = SeoSurface, textAlign = TextAlign.Center)
                        androidx.compose.material3.TextButton(onClick = { scanError = null }) {
                            Text("Scan again", color = SeoSurface)
                        }
                    }
                    else -> TicketQrCamera(
                        modifier = Modifier.fillMaxSize(),
                        onQrRead = { token ->
                            if (!isScanning && scanError == null) {
                                isScanning = true
                                coroutineScope.launch {
                                    SeoRouteApiClient.checkInTicketOnline(assignedEvent.id, token)
                                        .onSuccess { scan ->
                                            if (scan.result == "accepted") {
                                                // Show the result right away; the attendee list refreshes itself when reopened.
                                                val name = OrganizerRepository.attendeesList
                                                    .firstOrNull { it.id == scan.ticketId }?.name
                                                onScanSuccess(AttendeeCheckInItem(
                                                    id = scan.ticketId,
                                                    name = name ?: "Guest",
                                                    isCheckedIn = true
                                                ))
                                            } else {
                                                scanError = when (scan.result) {
                                                    "already_used", "duplicate" -> "This ticket has already been checked in."
                                                    "expired" -> "This QR expired. Ask the guest to open their ticket again."
                                                    "invalid" -> "This QR is invalid for the selected event."
                                                    else -> "Check-in was not accepted."
                                                }
                                            }
                                        }.onFailure {
                                            scanError = "Could not validate the ticket. Check your connection and scan again."
                                        }
                                    isScanning = false
                                }
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // "Secure QR verification" pill card (Figma node 109:1354, 284x65dp centered)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 284.dp)
                        .fillMaxWidth()
                        .height(65.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF3E456B)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_shield_check_white),
                            contentDescription = "Secure QR verification",
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(13.dp))
                        Column {
                            Text(
                                text = "Secure QR verification",
                                color = SeoSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 16.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tickets are validated online",
                                color = Color(0xFFD1D1E7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                lineHeight = 13.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/**
 * 18_Check_in_result 1 screen implementation (Figma node 109:1362).
 */
@Composable
fun CheckInResultScreen(
    attendeeName: String = "Jin Park",
    eventTitle: String = "Future Seoul Meetup",
    onScanNextTicketClick: () -> Unit,
    onBackToAttendeesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SeoBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(110.dp))

                // Double Circle Green Checkmark Badge (Figma nodes 109:1375, 109:1376, 109:1377)
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .clip(CircleShape)
                        .background(SeoGreenBg),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(SeoGreenText),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_success_check),
                            contentDescription = "Check-in successful",
                            modifier = Modifier.size(54.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                Text(
                    text = "Check-in successful",
                    color = SeoTextPrimary,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    lineHeight = 30.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "This ticket is now marked as used.",
                    color = SeoTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )

                Spacer(modifier = Modifier.height(40.dp))

                // Attendee & Event Details Card (Figma node 109:1381, 342x167dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(167.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = SeoSurface,
                    border = BorderStroke(1.dp, SeoBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "ATTENDEE",
                                color = SeoTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 13.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = attendeeName,
                                color = SeoTextPrimary,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 25.sp
                            )
                        }

                        HorizontalDivider(thickness = 1.dp, color = SeoBorder)

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Event",
                                    color = SeoTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal
                                )
                                Text(
                                    text = eventTitle,
                                    color = SeoTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Status",
                                    color = SeoTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal
                                )
                                Box(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .height(25.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(SeoGreenBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "CHECKED IN",
                                        color = SeoGreenText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Actions: "Scan next ticket" primary button + "Back to attendees" link
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 36.dp, bottom = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(53.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SeoPrimary)
                        .clickable { onScanNextTicketClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Scan next ticket",
                        color = SeoSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(17.dp))

                Text(
                    text = "Back to attendees",
                    color = SeoPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable { onBackToAttendeesClick() }
                        .padding(vertical = 4.dp, horizontal = 12.dp)
                )
            }
        }
    }
}
