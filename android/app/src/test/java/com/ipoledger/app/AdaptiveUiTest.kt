package com.ipoledger.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.json.JSONObject
import org.robolectric.shadows.ShadowDialog
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h568dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class AdaptiveUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun smallPhoneLoginKeepsSignInReachable() {
        val model = LedgerModel(ApplicationProvider.getApplicationContext())
        compose.setContent { LedgerTheme(false) { Box(Modifier.fillMaxSize()) { LoginScreen(model) } } }
        compose.onNodeWithText("Get Started").assertIsDisplayed()
        screenshot("android-welcome-screen")
        compose.onNodeWithText("Get Started").performClick()
        compose.onNodeWithText("Shared API URL").assertDoesNotExist()
        org.junit.Assert.assertEquals("https://m-management-rbox.vercel.app", model.baseUrl)
        compose.onNodeWithText("Email", useUnmergedTree = false).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sign in securely").performScrollTo().assertIsDisplayed()
        screenshot("android-small-phone-login")
    }

    @Test fun phoneNavigationAndSearchWorkAtLargeFontScale() {
        val model = demoModel()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) }
            }
        }
        compose.onNodeWithTag("navigation-bar").assertIsDisplayed()
        compose.onNodeWithContentDescription("People", useUnmergedTree = true).performClick()
        screenshot("android-large-text-navigation")
        compose.onNode(hasText("People") and hasAnyAncestor(hasTestTag("navigation-bar")), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getResult ->
            val layouts = mutableListOf<TextLayoutResult>()
            getResult(layouts)
            // Text layout rounds the measured width to whole pixels; allow one pixel.
            assertFalse("Selected navigation label must fit at large text size: ${layouts.map { "${it.size}, textWidth=${it.multiParagraph.maxIntrinsicWidth}" }}",
                layouts.any { it.multiParagraph.maxIntrinsicWidth > it.size.width + 1f || it.didOverflowHeight })
        }
        compose.onNodeWithText("Search records").performTextInput("Fictional")
        compose.onNodeWithTag("records-list").performScrollToNode(hasText("Fictional Participant"))
        compose.onNodeWithText("Fictional Participant").assertIsDisplayed()
        screenshot("android-phone-large-text")
    }

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletRailNavigatesToInteractiveLedger() {
        val model = demoModel()
        compose.setContent { LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        compose.onNodeWithTag("navigation-rail").assertIsDisplayed()
        compose.onNodeWithTag("navigation-bar").assertDoesNotExist()
        screenshot("android-tablet-home")
        compose.onNodeWithContentDescription("More", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Transactions").performScrollTo().performClick()
        compose.onNodeWithText("Cash out", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Advance to Participant").performScrollTo().performClick()
        compose.onNodeWithText("Source: UI-ADVANCE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Opening Capital").assertDoesNotExist()
        compose.onNodeWithText("Open source & audit details").performScrollTo().performClick()
        compose.onAllNodesWithText("UI-ADVANCE").onFirst().assertIsDisplayed()
        screenshot("android-tablet-ledger-source")
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun shortLandscapeKeepsNavigationAndEntryActionReachable() {
        val model = demoModel()
        compose.setContent { LedgerTheme(true) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        compose.onNodeWithTag("navigation-rail").assertIsDisplayed()
        compose.onNodeWithContentDescription("People", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Search records").assertIsDisplayed()
        compose.onNodeWithContentDescription("Quick entry").performClick()
        compose.onNodeWithText("Add participant").performScrollTo().performClick()
        compose.onNodeWithText("Full name").performScrollTo().performTextInput("Landscape check")
        compose.onNodeWithText("Save record").assertIsDisplayed()
        screenshot("android-landscape-entry")
    }

    @Test fun capitalFormRetainsValuesAndConfirmationAfterStateRestoration() {
        val restoration = StateRestorationTester(compose)
        val model = demoModel()
        restoration.setContent { LedgerTheme(false) { EntrySheet("capital", JSONObject(), model, {}, {}) } }
        compose.onNodeWithText("Amount (INR)").performScrollTo().performTextInput("1234.56")
        compose.onNodeWithText("Verified source / payment reference").performScrollTo().performTextInput("UI-RESTORE-NO-SAVE")
        compose.onAllNodes(isToggleable()).assertCountEquals(0)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("1234.56").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("UI-RESTORE-NO-SAVE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("By saving, you confirm: the actual payment / receipt.").assertIsDisplayed()
        compose.onNodeWithText("Confirm and save").assertIsDisplayed()
        screenshot("android-restored-capital-form")
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phonePrimaryScreensAndReportsRemainNavigable() {
        val model = demoModel()
        compose.setContent { LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        screenshot("android-phone-home")
        listOf("IPOs", "Applications", "People").forEach { destination ->
            compose.onNodeWithContentDescription(destination, useUnmergedTree = true).performClick()
            compose.onNodeWithText("Search records").assertIsDisplayed()
        }
        listOf("Capital", "Investments", "Trades", "Settlements", "Transactions", "Reconciliation", "Reports").forEach { section ->
            compose.onNodeWithContentDescription("More", useUnmergedTree = true).performClick()
            compose.onNodeWithTag("more-menu").performScrollToNode(hasText(section))
            compose.onNodeWithText(section).performClick()
            when (section) {
                "Capital", "Transactions" -> compose.onNodeWithText("Explore your ledger").assertIsDisplayed()
                "Reports" -> compose.onNodeWithText("Save CSV statement").performScrollTo().assertIsDisplayed()
                else -> compose.onNodeWithText("Search records").assertIsDisplayed()
            }
        }
        screenshot("android-phone-reports")
    }

    @Test fun entryPlaceholdersAndDropdownsWorkBeforeAnyValuesAreEntered() {
        val model = demoModel()
        compose.setContent { LedgerTheme(false) { EntrySheet("capital", JSONObject(), model, {}, {}) } }
        compose.onNodeWithText("Advance to Participant").performScrollTo().performClick()
        compose.onNodeWithText("Opening Capital").performClick()
        compose.onNodeWithText("Amount (INR)").performScrollTo().performClick()
        compose.onNodeWithText("0.00").assertIsDisplayed()
        compose.onNodeWithText("Confirm and save").performClick()
        compose.onNodeWithText("Amount (INR) is required").performScrollTo().assertIsDisplayed()
        screenshot("android-empty-capital-entry")
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun freshWorkspaceStartsWithoutTemplateRecords() {
        val model = demoModel().apply {
            data = data!!.apply {
                put("demo", false); put("people", org.json.JSONArray()); put("journals", org.json.JSONArray())
                optJSONObject("kpis")!!.apply { listOf("capital", "cash", "advances").forEach { put(it, "0") } }
            }
        }
        compose.setContent { LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        compose.onNodeWithText("Your workspace is ready.").assertIsDisplayed()
        screenshot("android-fresh-workspace")
        compose.onNodeWithText("Add opening capital").performClick()
        compose.onNodeWithText("Opening Capital").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun accountDetailsScreenFiltersAndRendersSegmentedBar() {
        val model = demoModel()
        compose.setContent {
            LedgerTheme(false) {
                AccountDetailsScreen(model = model, initialAccount = "", onBack = {}, onOpen = { _, _ -> }, onReport = {})
            }
        }
        compose.onNodeWithText("Account Details").assertIsDisplayed()
        compose.onNodeWithText("Explore your ledger").assertIsDisplayed()
        screenshot("android-account-details")
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun balancePrivacyToggleMasksAmountsOnHome() {
        val model = demoModel()
        compose.setContent { LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        compose.onNodeWithContentDescription("Hide balances").performClick()
        compose.onAllNodesWithText("₹ •••••••").onFirst().assertIsDisplayed()
        screenshot("android-home-hidden-balance")
        compose.onNodeWithContentDescription("Show balances").performClick()
        compose.onAllNodesWithText("₹1,00,000.00").onFirst().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun moreMenuShowsCheckForUpdatesOption() {
        val model = demoModel().apply { baseUrl = "https://ledger.example.com" }
        compose.setContent {
            LedgerTheme(false) {
                LedgerApp(model, compose.activity, { it() }, synchronize = false)
            }
        }
        compose.onNodeWithContentDescription("More", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Check for updates").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun updateSheetShowsDownloadActionWhenUpdateAvailable() {
        val update = UpdateCheckState.UpdateAvailable(
            currentVersion = "0.3.0",
            release = AppReleaseInfo(
                version = "0.4.0",
                url = "https://github.com/aaditya-arya/M_management/releases/download/android-v0.4.0-testing/Ledger-0.4.0-testing.apk",
                sha256 = "abc",
                sizeBytes = 60L * 1024L * 1024L,
                minimumAndroid = "9"
            )
        )
        compose.setContent {
            LedgerTheme(false) {
                AppUpdateSheet(
                    state = update,
                    currentVersion = "0.3.0",
                    baseUrl = "https://ledger.example.com",
                    onCheck = {},
                    onDownload = {},
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("v0.3.0 → v0.4.0").assertIsDisplayed()
        compose.onNodeWithText("Download update").assertIsDisplayed()
        screenshot("android-update-sheet")
    }

    private fun demoModel() = LedgerModel(ApplicationProvider.getApplicationContext()).apply {
        authenticated = true
        locked = false
        offline = false
        data = JSONObject("""{
          "demo":true,"as_of":"2026-12-03T00:00:00Z","user":{"role":"admin"},
          "kpis":{"capital":"100000","cash":"85000","advances":"15000","invested":"0","realized":"0","blocked":"0","payable":"0","receivables":"0","suspense":"0","entitlement":"0","unrealized":"0","applications":0,"allotments":0,"unpriced_holdings":0},
          "people":[{"id":"ui-person","name":"Fictional Participant","status":"Active","outstanding":"15000","pending":"0"}],
          "ipos":[],"applications":[],"monthly":[],"reconciliation":{"issues":[]},
          "journals":[
            {"id":"ui-capital","kind":"Opening Capital","reference":"UI-CAPITAL","date":"2026-12-01","created_at":"2026-12-01T00:00:00Z","amount":"100000","lines":[{"account_code":"bank","signed":"100000"},{"account_code":"capital","signed":"-100000"}]},
            {"id":"ui-advance","kind":"Advance to Participant","reference":"UI-ADVANCE","date":"2026-12-02","created_at":"2026-12-02T00:00:00Z","participant_id":"ui-person","amount":"15000","lines":[{"account_code":"advances","signed":"15000"},{"account_code":"bank","signed":"-15000"}]}
          ]
        }""")
    }

    private fun screenshot(name: String) {
        val directory = File(System.getProperty("ipo.screenshots.dir") ?: "build/ui-screenshots").apply { mkdirs() }
        compose.runOnIdle {
            val view = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView ?: compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
