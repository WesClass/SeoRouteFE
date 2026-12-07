package com.example.seoroute.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seoroute.R
import com.example.seoroute.model.NavTab
import com.example.seoroute.model.SeoEvent
import com.example.seoroute.model.VibeCategory
import com.example.seoroute.network.EventTranslator
import com.example.seoroute.network.SeoRouteApiClient
import com.example.seoroute.ui.components.EventHorizontalCard
import com.example.seoroute.ui.components.SelectableFilterPill
import com.example.seoroute.ui.components.SeoRouteBottomNavBar
import com.example.seoroute.ui.components.SeoSearchBar
import com.example.seoroute.ui.theme.SeoBackground
import com.example.seoroute.ui.theme.SeoBorder
import com.example.seoroute.ui.theme.SeoFilterChipBg
import com.example.seoroute.ui.theme.SeoMapBlock
import com.example.seoroute.ui.theme.SeoPrimary
import com.example.seoroute.ui.theme.SeoPrimaryLight
import com.example.seoroute.ui.theme.SeoSurface
import com.example.seoroute.ui.theme.SeoTextPrimary
import com.example.seoroute.ui.theme.SeoTextSecondary
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

data class EventFilterState(
    val admissionType: String = "All events",
    val locationType: String = "Any",
    val daysAhead: Long? = null,
    val category: String = "Any"
)

// Your Explore Events Page
@Composable
fun ExploreEventsScreen(
    showFilterOverlay: Boolean,
    onToggleFilterOverlay: (Boolean) -> Unit,
    selectedNavTab: NavTab,
    onNavTabSelected: (NavTab) -> Unit,
    onBackClick: () -> Unit,
    onEventClick: (SeoEvent) -> Unit,
    modifier: Modifier = Modifier,
    initialCategory: VibeCategory? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    val defaultFilters = EventFilterState()
    val initialFilters = defaultFilters.copy(category = initialCategory?.label ?: defaultFilters.category)
    var filters by remember(initialCategory) { mutableStateOf(initialFilters) }
    var draftFilters by remember(initialCategory) { mutableStateOf(initialFilters) }
    var newestFirst by remember { mutableStateOf(true) }
    val query = searchQuery.trim().take(200)
    val quickFilters = buildList {
        add("All" to defaultFilters)
        val visibleCategory = VibeCategory.entries.find { it.label == filters.category } ?: VibeCategory.MUSIC
        add(visibleCategory.filterLabel to defaultFilters.copy(category = visibleCategory.label))
        add("Free open" to defaultFilters.copy(admissionType = "Free open"))
        add("Outdoor venues" to defaultFilters.copy(locationType = "Outdoor"))
    }

    var page by remember(query, filters, newestFirst) { mutableStateOf(1) }
    var retry by remember { mutableStateOf(0) }
    var displayedEvents by remember(query, filters, newestFirst) { mutableStateOf(emptyList<SeoEvent>()) }
    var total by remember(query, filters, newestFirst) { mutableStateOf<Int?>(null) }
    var totalPages by remember(query, filters, newestFirst) { mutableStateOf(0) }
    var isLoading by remember(query, filters, newestFirst) { mutableStateOf(true) }
    var hasError by remember(query, filters, newestFirst) { mutableStateOf(false) }

    LaunchedEffect(query, filters, newestFirst, page, retry, EventTranslator.enabled.value) {
        isLoading = true
        hasError = false
        if (query.isNotEmpty() && page == 1) delay(300)
        // Seoul events are stored in Korean, so an English query ("festival") is also searched in Korean ("축제").
        val koreanQuery = if (query.isNotEmpty()) EventTranslator.searchQueryInKorean(query) else null
        suspend fun fetch(q: String) = SeoRouteApiClient.fetchPublicEvents(
            query = q,
            category = filters.category.takeUnless { it == "Any" },
            accessType = when (filters.admissionType) {
                "Free open" -> "free_open"
                "Booking" -> "free_booking"
                "Paid" -> "paid"
                else -> null
            },
            isOutdoor = when (filters.locationType) {
                "Outdoor" -> true
                "Indoor" -> false
                else -> null
            },
            sort = if (newestFirst) "newest" else "soonest",
            page = page,
            to = filters.daysAhead?.let {
                LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(it - 1).toString()
            }
        )
        val primary = fetch(query)
        val extra = koreanQuery?.let { fetch(it).getOrNull() }
        val result = primary.getOrNull()
        if (result == null && extra == null) {
            hasError = true
        } else {
            val pageEvents = (result?.events.orEmpty() + extra?.events.orEmpty()).distinctBy(SeoEvent::id)
            displayedEvents = if (page == 1) pageEvents else
                (displayedEvents + pageEvents).distinctBy(SeoEvent::id)
            totalPages = maxOf(result?.totalPages ?: 0, extra?.totalPages ?: 0)
            // One page each: count the merged list so an event matching both queries is not counted twice.
            total = if (totalPages <= 1) displayedEvents.size else (result?.total ?: 0) + (extra?.total ?: 0)
        }
        isLoading = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = SeoBackground,
            bottomBar = {
                SeoRouteBottomNavBar(
                    selectedTab = selectedNavTab,
                    onTabSelected = onNavTabSelected
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
            ) {
                Spacer(modifier = Modifier.height(22.dp))

                // Top Header: Circular Back Button + Explore title & subtitle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(35.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE5E4F7))
                            .clickable { onBackClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_back_arrow),
                            contentDescription = "Back",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(22.dp))
                    Column {
                        Text(
                            text = "Explore",
                            color = SeoTextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Find what inspires you in Seoul",
                            color = SeoTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Search bar with filter icon
                SeoSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Exhibitions, music, festivals...",
                    showFilterButton = true,
                    onFilterClick = {
                        draftFilters = filters
                        onToggleFilterOverlay(true)
                    }
                )

                Spacer(modifier = Modifier.height(17.dp))

                // Horizontal quick filter pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    quickFilters.forEach { (label, quickFilter) ->
                        val isSelected = filters == quickFilter
                        SelectableFilterPill(
                            text = label,
                            selected = isSelected,
                            onClick = { filters = if (isSelected) defaultFilters else quickFilter },
                            unselectedBackgroundColor = SeoSurface,
                            height = 32.dp,
                            horizontalPadding = if (label == "All") 17.dp else 22.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = total?.let { "$it event${if (it == 1) "" else "s"} found" }.orEmpty(),
                        color = SeoTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                    TextButton(onClick = { newestFirst = !newestFirst }) {
                        Text(if (newestFirst) "Newest" else "Soonest")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Events List
                Column(
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    displayedEvents.forEach { event ->
                        EventHorizontalCard(
                            event = event,
                            onClick = { onEventClick(event) }
                        )
                    }
                    when {
                        isLoading -> Text("Loading events…", color = SeoTextSecondary)
                        hasError -> {
                            Text("Couldn’t load events.", color = SeoTextSecondary)
                            TextButton(onClick = { retry++ }) { Text("Retry") }
                        }
                        displayedEvents.isEmpty() -> Text("No matching events.", color = SeoTextSecondary)
                        page < totalPages -> TextButton(onClick = {
                            isLoading = true
                            page++
                        }) { Text("Load more") }
                        else -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Event Filter Overlay
        if (showFilterOverlay) {
            EventFilterSheetOverlay(
                filterState = draftFilters,
                onFilterStateChange = { draftFilters = it },
                onReset = { draftFilters = defaultFilters },
                onApply = {
                    filters = draftFilters
                    onToggleFilterOverlay(false)
                },
                onDismiss = { onToggleFilterOverlay(false) }
            )
        }
    }
}

// Your Event Filter
@Composable
fun EventFilterSheetOverlay(
    filterState: EventFilterState,
    onFilterStateChange: (EventFilterState) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x66192238))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() }
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.805f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* consume click inside sheet */ },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = SeoSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 40.dp, height = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(SeoMapBlock)
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Header: Filter Icon + "Filter events" + "Reset"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_filter_sliders),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Filter events",
                                color = SeoTextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Reset",
                            color = SeoPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onReset() }
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    HorizontalDivider(thickness = 1.dp, color = SeoBorder)
                    Spacer(modifier = Modifier.height(22.dp))

                    // 1. Admission type
                    Text(
                        text = "Admission type",
                        color = SeoTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf("All events", "Free open", "Booking", "Paid").forEach { option ->
                            SelectableFilterPill(
                                text = option,
                                selected = filterState.admissionType == option,
                                onClick = {
                                    onFilterStateChange(filterState.copy(admissionType = option))
                                },
                                unselectedBackgroundColor = SeoFilterChipBg,
                                height = 35.dp,
                                horizontalPadding = 18.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // 2. Location type
                    Text(
                        text = "Location type",
                        color = SeoTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf("Any", "Indoor", "Outdoor").forEach { option ->
                            SelectableFilterPill(
                                text = option,
                                selected = filterState.locationType == option,
                                onClick = {
                                    onFilterStateChange(filterState.copy(locationType = option))
                                },
                                unselectedBackgroundColor = SeoFilterChipBg,
                                height = 35.dp,
                                horizontalPadding = 20.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // 3. Date
                    Text(
                        text = "Date",
                        color = SeoTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SeoFilterChipBg)
                            .clickable {
                                val daysAhead = when (filterState.daysAhead) {
                                    null -> 7L
                                    7L -> 30L
                                    else -> null
                                }
                                onFilterStateChange(filterState.copy(daysAhead = daysAhead))
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_calendar),
                            contentDescription = "Calendar",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = filterState.daysAhead?.let { "Next $it days" } ?: "Any date",
                            color = SeoTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // 4. Category
                    Text(
                        text = "Category",
                        color = SeoTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        (listOf("Any") + VibeCategory.entries.map { it.label }).forEach { option ->
                            SelectableFilterPill(
                                text = option,
                                selected = filterState.category == option,
                                onClick = {
                                    onFilterStateChange(filterState.copy(category = option))
                                },
                                unselectedBackgroundColor = SeoFilterChipBg,
                                height = 35.dp,
                                horizontalPadding = 16.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }

                Box(
                    modifier = Modifier
                        .padding(bottom = 32.dp, top = 8.dp)
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SeoPrimary)
                        .clickable { onApply() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Show events",
                        color = SeoSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
