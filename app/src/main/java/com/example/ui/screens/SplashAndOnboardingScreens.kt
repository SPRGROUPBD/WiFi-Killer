package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AppLanguage
import com.example.i18n.UiText
import com.example.ui.components.LocalDrawableImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Screen 1: Splash Screen
 */
@Composable
fun SplashScreen(
    language: AppLanguage,
    isReady: Boolean,
    onboardingCompleted: Boolean,
    onNavigateNext: (goToOnboarding: Boolean) -> Unit
) {
    val strings = UiText.of(language)
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, animationSpec = tween(450))
    }

    LaunchedEffect(isReady) {
        if (isReady) {
            delay(950)
            onNavigateNext(!onboardingCompleted)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(104.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    LocalDrawableImage(
                        drawableRes = R.drawable.icon_wifi_killer_fg,
                        contentDescription = strings.appName,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFFEF3C7),
                textAlign = TextAlign.Center
            )
        }
    }
}

private data class OnboardingPage(
    val icon: ImageVector,
    val titleEn: String,
    val titleBn: String,
    val bodyEn: String,
    val bodyBn: String
)

/**
 * Screen 2: Onboarding
 */
@Composable
fun OnboardingScreen(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onFinishToDashboard: () -> Unit
) {
    val strings = UiText.of(language)
    val isBn = language == AppLanguage.BENGALI
    val pages = remember {
        listOf(
            OnboardingPage(
                icon = Icons.Default.Mosque,
                titleEn = "Pray on Time. Stay Focused.",
                titleBn = "সময়মতো নামাজ পড়ুন। মনোযোগী থাকুন।",
                bodyEn = "WiFi Killer calculates all 5 daily Salah times for your location and automatically pauses your phone's connection so you can pray distraction-free.",
                bodyBn = "WiFi Killer আপনার অবস্থানের জন্য দৈনিক ৫ ওয়াক্ত নামাজের সময়সূচি গণনা করে এবং নামাজের সময় ফোনের সংযোগ স্বয়ংক্রিয়ভাবে বন্ধ করে দেয়।"
            ),
            OnboardingPage(
                icon = Icons.Default.Smartphone,
                titleEn = "Automatic Phone Pause & Restore",
                titleBn = "স্বয়ংক্রিয় ফোন বিরতি ও পুনরায় চালু",
                bodyEn = "No router setup needed. On Android 8–9 it toggles WiFi directly; on Android 10+ it uses an on-device Focus VPN to pause internet during Salah and reconnect automatically.",
                bodyBn = "কোনো রাউটার সেটআপ লাগবে না। Android 8–9 এ সরাসরি WiFi বন্ধ/চালু হবে; Android 10+ এ লোকাল Focus VPN দিয়ে নামাজের সময় ইন্টারনেট বন্ধ হয়ে সময় শেষে অটো চালু হবে।"
            ),
            OnboardingPage(
                icon = Icons.Default.Lock,
                titleEn = "100% On-Device & Private",
                titleBn = "সম্পূর্ণ নিরাপদ ও ফোনের ভেতরেই কাজ করে",
                bodyEn = "All prayer calculations and focus controls run locally on your phone with zero external servers or tracking.",
                bodyBn = "নামাজের হিসাব ও ফোকাস কন্ট্রোল সম্পূর্ণ আপনার ফোনের ভেতরেই চলে—কোনো বাইরের সার্ভার বা ট্র্যাকিং নেই।"
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                    modifier = Modifier.testTag("onboarding_lang_en")
                ) {
                    Text("English")
                }
                OutlinedButton(
                    onClick = { onSelectLanguage(AppLanguage.BENGALI) },
                    modifier = Modifier.testTag("onboarding_lang_bn")
                ) {
                    Text("বাংলা")
                }
            }
            TextButton(
                onClick = onFinishToDashboard,
                modifier = Modifier.testTag("onboarding_skip_button")
            ) {
                Text(strings.skipBtn)
            }
        }

        Spacer(Modifier.height(12.dp))

        LocalDrawableImage(
            drawableRes = R.drawable.img_onboarding_hero,
            contentDescription = strings.tagline,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(24.dp))
        )

        Spacer(Modifier.height(20.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) { index ->
            val page = pages[index]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (isBn) page.titleBn else page.titleEn,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isBn) page.bodyBn else page.bodyEn,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pages.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .size(if (active) 10.dp else 7.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        if (pagerState.currentPage < pages.lastIndex) {
            Button(
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .height(52.dp)
                    .testTag("onboarding_next_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(strings.continueBtn)
            }
        } else {
            Button(
                onClick = onFinishToDashboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .height(52.dp)
                    .testTag("onboarding_get_started_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(strings.getStarted)
            }
        }
    }
}
