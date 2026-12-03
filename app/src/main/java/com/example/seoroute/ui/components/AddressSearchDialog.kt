package com.example.seoroute.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.seoroute.network.KakaoLocalApi
import com.example.seoroute.network.KakaoPlace
import com.example.seoroute.ui.theme.SeoPrimary
import com.example.seoroute.ui.theme.SeoSurface
import com.example.seoroute.ui.theme.SeoTextPrimary
import com.example.seoroute.ui.theme.SeoTextSecondary
import kotlinx.coroutines.launch

/** "Select Address": search Kakao places by name or address and pick one for the event venue. */
@Composable
fun AddressSearchDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSelect: (KakaoPlace) -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<KakaoPlace>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun search() {
        if (query.isBlank() || loading) return
        loading = true
        error = null
        scope.launch {
            KakaoLocalApi.searchPlaces(query)
                .onSuccess { results = it }
                .onFailure { error = it.message ?: "Address search failed." }
            loading = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SeoSurface)
                .padding(20.dp)
        ) {
            Text("Select address", color = SeoTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Search a venue name or address in Korea, e.g. 롤링홀 or Seoul Plaza.",
                color = SeoTextSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Venue or address") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { search() }, enabled = query.isNotBlank() && !loading) {
                    Text(if (loading) "Searching…" else "Search", color = SeoPrimary, fontWeight = FontWeight.Bold)
                }
            }
            error?.let { Text(it, color = SeoTextSecondary, fontSize = 12.sp) }
            val list = results
            if (list != null && list.isEmpty()) {
                Text("No places found. Try another name or address.", color = SeoTextSecondary, fontSize = 12.sp)
            }
            if (!list.isNullOrEmpty()) {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(list) { place ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(place) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(place.name, color = SeoTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(place.address, color = SeoTextSecondary, fontSize = 12.sp)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
