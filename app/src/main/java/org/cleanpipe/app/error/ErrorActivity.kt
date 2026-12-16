/*
 * SPDX-FileCopyrightText: 2015-2026 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.app.error

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import com.grack.nanojson.JsonWriter
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.R
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.Localization
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.themeAccent

/**
 * This activity is used to show error details and allow reporting them in various ways.
 * Use [ErrorUtil.openActivity] to correctly open this activity.
 */
class ErrorActivity : AppCompatActivity() {
    private lateinit var errorInfo: ErrorInfo
    private lateinit var currentTimeStamp: String
    private var userComment: String = ""

    private val contentCountryString: String
        get() = Localization.getPreferredContentCountry(this).countryCode

    private val contentLanguageString: String
        get() = Localization.getPreferredLocalization(this).localizationCode

    private val appLanguage: String
        get() = Localization.getAppLocale().toString()

    private val osString: String
        get() {
            val name = System.getProperty("os.name")!!
            val osBase = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Build.VERSION.BASE_OS.ifEmpty { "Android" }
            } else {
                "Android"
            }
            return "$name $osBase ${Build.VERSION.RELEASE} - ${Build.VERSION.SDK_INT}"
        }

    private val errorEmailSubject: String
        get() = "$ERROR_EMAIL_SUBJECT ${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this)
        enableEdgeToEdge()

        errorInfo = IntentCompat.getParcelableExtra(intent, ERROR_INFO, ErrorInfo::class.java)!!
        currentTimeStamp = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        // Print stack trace once again for debugging
        errorInfo.stackTraces.forEach { Log.e(TAG, it) }

        val infoDetails = buildInfo(errorInfo)
        val errorMessage = errorInfo.getMessage(this).toString()
        val stackTraceText = formErrorText(errorInfo.stackTraces)

        setContent {
            UiScreenTheme(uiTheme(this), themeAccent(this)) {
                var comment by remember { mutableStateOf("") }
                ErrorReportScreen(
                    errorMessage = errorMessage,
                    infoDetails = infoDetails,
                    stackTraceText = stackTraceText,
                    comment = comment,
                    onCommentChange = {
                        comment = it
                        userComment = it
                    },
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onShareJson = {
                        ShareUtils.shareText(
                            applicationContext,
                            getString(R.string.error_report_title),
                            buildJson()
                        )
                    },
                    onEmail = { openPrivacyPolicyDialog(this, "EMAIL") },
                    onCopy = { ShareUtils.copyToClipboard(this, buildMarkdown()) },
                    onGitHub = { openPrivacyPolicyDialog(this, "GITHUB") }
                )
            }
        }
    }

    private fun openPrivacyPolicyDialog(context: Context, action: String) {
        showInfoBoxDialog(
            context = context,
            theme = uiTheme(context),
            title = context.getString(R.string.privacy_policy_title),
            message = context.getString(R.string.start_accept_privacy_policy),
            primaryLabel = context.getString(R.string.accept),
            onPrimary = {
                if (action == "EMAIL") {
                    val intent = Intent(Intent.ACTION_SENDTO)
                        .setData("mailto:".toUri())
                        .putExtra(Intent.EXTRA_EMAIL, arrayOf(ERROR_EMAIL_ADDRESS))
                        .putExtra(Intent.EXTRA_SUBJECT, errorEmailSubject)
                        .putExtra(Intent.EXTRA_TEXT, buildJson())
                    ShareUtils.openIntentInApp(context, intent)
                } else if (action == "GITHUB") {
                    ShareUtils.openUrlInApp(this, ERROR_GITHUB_ISSUE_URL)
                }
            },
            doodle = InfoboxDoodle.CAUTION,
            secondaryLabel = context.getString(R.string.decline),
            neutralLabel = context.getString(R.string.read_privacy_policy),
            onNeutral = {
                ShareUtils.openUrlInApp(context, context.getString(R.string.privacy_policy_url))
            },
            dismissOnNeutral = false,
            dismissible = false
        )
    }

    private fun formErrorText(stacktrace: Array<String>): String {
        val separator = "-------------------------------------"
        return stacktrace.joinToString("$separator\n", "$separator\n", separator)
    }

    private fun buildInfo(info: ErrorInfo): String = buildString {
        appendLine(info.userAction.message)
        appendLine(info.request)
        appendLine(contentLanguageString)
        appendLine(contentCountryString)
        appendLine(appLanguage)
        appendLine(info.getServiceName())
        appendLine(currentTimeStamp)
        appendLine(packageName)
        appendLine(BuildConfig.VERSION_NAME)
        append(osString)
    }

    private fun buildJson(): String {
        try {
            return JsonWriter.string()
                .`object`()
                .value("user_action", errorInfo.userAction.message)
                .value("request", errorInfo.request)
                .value("content_language", contentLanguageString)
                .value("content_country", contentCountryString)
                .value("app_language", appLanguage)
                .value("service", errorInfo.getServiceName())
                .value("package", packageName)
                .value("version", BuildConfig.VERSION_NAME)
                .value("os", osString)
                .value("time", currentTimeStamp)
                .array("exceptions", errorInfo.stackTraces.toList())
                .value("user_comment", userComment)
                .end()
                .done()
        } catch (exception: Exception) {
            Log.e(TAG, "Error while erroring: Could not build json", exception)
        }
        return ""
    }

    private fun buildMarkdown(): String {
        try {
            return buildString(1024) {
                if (userComment.isNotEmpty()) {
                    appendLine(userComment)
                }

                appendLine("## Exception")
                appendLine("* __User Action:__ ${errorInfo.userAction.message}")
                appendLine("* __Request:__ ${errorInfo.request}")
                appendLine("* __Content Country:__ $contentCountryString")
                appendLine("* __Content Language:__ $contentLanguageString")
                appendLine("* __App Language:__ $appLanguage")
                appendLine("* __Service:__ ${errorInfo.getServiceName()}")
                appendLine("* __Timestamp:__ $currentTimeStamp")
                appendLine("* __Package:__ $packageName")
                appendLine("* __Service:__ ${errorInfo.getServiceName()}")
                appendLine("* __Version:__ ${BuildConfig.VERSION_NAME}")
                appendLine("* __OS:__ $osString")

                if (errorInfo.stackTraces.size > 1) {
                    append("<details><summary><b>Exceptions (")
                    append(errorInfo.stackTraces.size)
                    append(")</b></summary><p>\n")
                }

                errorInfo.stackTraces.forEachIndexed { index, stacktrace ->
                    append("<details><summary><b>Crash log ")
                    if (errorInfo.stackTraces.size > 1) {
                        append(index + 1)
                    }
                    append("</b>")
                    append("</summary><p>\n")
                    append("\n```\n$stacktrace\n```\n")
                    append("</details>\n")
                }

                if (errorInfo.stackTraces.size > 1) {
                    append("</p></details>\n")
                }

                append("<hr>\n")
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Error while erroring: Could not build markdown", exception)
            return ""
        }
    }

    companion object {
        private val TAG = ErrorActivity::class.java.toString()
        const val ERROR_INFO = "error_info"
        private const val ERROR_EMAIL_ADDRESS = "sendsans@protonmail.com"
        private const val ERROR_EMAIL_SUBJECT = "Exception in "
        private const val ERROR_GITHUB_ISSUE_URL = "https://github.com/TeamNewPipe/NewPipe/issues"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ErrorReportScreen(
    errorMessage: String,
    infoDetails: String,
    stackTraceText: String,
    comment: String,
    onCommentChange: (String) -> Unit,
    onBack: () -> Unit,
    onShareJson: () -> Unit,
    onEmail: () -> Unit,
    onCopy: () -> Unit,
    onGitHub: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.error_report_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.cancel)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onShareJson) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = stringResource(R.string.share)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${stringResource(R.string.sorry_string)}\n${stringResource(R.string.guru_meditation)}",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error
            )

            val commentShape = RoundedCornerShape(14.dp)
            TextField(
                value = comment,
                onValueChange = onCommentChange,
                label = { Text(stringResource(R.string.what_happened_headline)) },
                shape = commentShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(3.dp, commentShape, clip = false),
                minLines = 3
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onCopy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(android.R.string.copy))
                }
                FilledTonalButton(onClick = onEmail, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.error_report_button_text))
                }
                Button(onClick = onGitHub, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.error_report_open_issue_button_text))
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.error_details_headline),
                style = MaterialTheme.typography.titleSmall
            )

            Surface(
                tonalElevation = 2.dp,
                shadowElevation = 4.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.info_labels),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SelectionContainer {
                        Text(
                            text = infoDetails,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Surface(
                tonalElevation = 1.dp,
                shadowElevation = 4.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = stackTraceText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
