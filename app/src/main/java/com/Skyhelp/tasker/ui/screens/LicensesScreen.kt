package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.Skyhelp.tasker.R

/**
 * 开源许可（独立法律页，与关于页的「鸣谢」分开）。
 *
 * 列表依据当前 `app/build.gradle.kts` 的运行时依赖核对（读取 Maven POM / LICENSE）：
 * - AndroidX / Jetpack Compose / Material Components：Apache License 2.0
 * - Shizuku API / Provider：MIT License（Copyright (c) 2021 RikkaW）
 * - Kotlin / kotlinx.coroutines（经 Kotlin 与 AndroidX 传递）：Apache License 2.0
 * 测试依赖（JUnit / Espresso）不随应用发布，不列入。
 */
private data class LicenseEntry(
    val name: String,
    val detail: String,
    val holder: String,
    val license: String
)

private val THIRD_PARTY = listOf(
    LicenseEntry(
        name = "AndroidX / Jetpack Compose",
        detail = "core-ktx、activity-compose、lifecycle、Compose UI / Graphics / Material3 / Material Icons Core 及相关 AndroidX 传递依赖",
        holder = "The Android Open Source Project",
        license = "Apache License 2.0"
    ),
    LicenseEntry(
        name = "Material Components for Android",
        detail = "com.google.android.material:material",
        holder = "The Android Open Source Project",
        license = "Apache License 2.0"
    ),
    LicenseEntry(
        name = "Shizuku API / Provider",
        detail = "dev.rikka.shizuku:api、provider",
        holder = "Copyright (c) 2021 RikkaW",
        license = "MIT License"
    ),
    LicenseEntry(
        name = "Kotlin / kotlinx.coroutines",
        detail = "Kotlin 标准库与协程运行库",
        holder = "JetBrains s.r.o.",
        license = "Apache License 2.0"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val apacheText = remember {
        ctx.resources.openRawResource(R.raw.apache_license_2_0)
            .bufferedReader().use { it.readText() }
    }
    val appMitText = remember {
        ctx.resources.openRawResource(R.raw.license_mit_skytasker)
            .bufferedReader().use { it.readText() }
    }
    val shizukuMitText = remember {
        ctx.resources.openRawResource(R.raw.license_mit_shizuku)
            .bufferedReader().use { it.readText() }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("开源许可") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "SkyTasker 使用了以下开源项目；各组件的版权与许可证如下。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SectionLabel("本应用")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(text = "SkyTasker", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "MIT License · Copyright (c) 2026 KS ACH",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SectionLabel("第三方组件")
            THIRD_PARTY.forEach { e ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(text = e.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = e.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${e.holder} · ${e.license}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Text(
                text = "JUnit、Espresso 等仅用于开发测试，不随应用发布。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SectionLabel("许可证全文 · Apache License 2.0")
            LicenseBody(apacheText)
            SectionLabel("许可证全文 · MIT License（SkyTasker）")
            LicenseBody(appMitText)
            SectionLabel("许可证全文 · MIT License（Shizuku）")
            LicenseBody(shizukuMitText)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun LicenseBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
