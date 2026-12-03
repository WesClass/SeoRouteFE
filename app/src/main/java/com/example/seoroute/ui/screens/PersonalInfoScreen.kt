package com.example.seoroute.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seoroute.R
import com.example.seoroute.model.AuthRepository
import com.example.seoroute.ui.theme.SeoBackground
import com.example.seoroute.ui.theme.SeoPrimary
import com.example.seoroute.ui.theme.SeoPrimaryLight
import com.example.seoroute.ui.theme.SeoTextPrimary
import com.example.seoroute.ui.theme.SeoTextSecondary
import kotlinx.coroutines.launch

/** Human-readable label for a backend role ("attendee", "organizer", ...). */
internal fun roleLabel(role: String?): String = when (role?.lowercase()) {
    "organizer" -> "ORGANIZER"
    "ticketing" -> "TICKETING STAFF"
    "admin" -> "ADMIN"
    else -> "END USER"
}

// Personal information: view account details and edit the display name.
@Composable
fun PersonalInfoScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentUser = AuthRepository.currentUser.value
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(currentUser?.username.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // message to isError

    val trimmed = name.trim()
    val canSave = !isSaving && currentUser != null && trimmed.isNotEmpty() && trimmed != currentUser.username

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SeoBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_header_back),
                    contentDescription = "Back",
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { onBackClick() }
                )
                Spacer(modifier = Modifier.width(15.dp))
                Text(
                    text = "Personal information",
                    color = SeoTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(SeoPrimaryLight)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = trimmed.firstOrNull()?.uppercaseChar()?.toString() ?: "R",
                    color = SeoPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            AuthFormField(
                label = "Display name",
                value = name,
                onValueChange = {
                    if (it.length <= 120) name = it
                    feedback = null
                },
                placeholder = "Your name",
                iconRes = R.drawable.ic_auth_user
            )
            Spacer(modifier = Modifier.height(16.dp))
            AuthFormField(
                label = "Email",
                value = currentUser?.email.orEmpty(),
                onValueChange = {},
                placeholder = "",
                iconRes = R.drawable.ic_auth_mail,
                readOnly = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Your email comes from your sign-in account and can't be changed here.",
                color = SeoTextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
            Spacer(modifier = Modifier.height(16.dp))

            feedback?.let { (message, isError) ->
                Spacer(modifier = Modifier.height(16.dp))
                AuthFeedbackBanner(message = message, isError = isError)
            }

            Spacer(modifier = Modifier.height(24.dp))

            AuthPrimaryButton(
                text = if (isSaving) "Saving..." else "Save changes",
                onClick = {
                    if (!canSave) return@AuthPrimaryButton
                    isSaving = true
                    feedback = null
                    scope.launch {
                        AuthRepository.updateProfile(name)
                            .onSuccess {
                                name = it.username
                                feedback = "Profile updated." to false
                            }
                            .onFailure {
                                feedback = (it.message ?: "Could not update your profile.") to true
                            }
                        isSaving = false
                    }
                },
                modifier = Modifier.alpha(if (canSave) 1f else 0.5f)
            )

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
