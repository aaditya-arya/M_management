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
        org.junit.Assert.assertEquals("https://m-management-eta.vercel.app", model.baseUrl)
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

    @Test @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun applicationsScreenShowsMoneySummaryAndBulkBlockActionsOnSmallPhone() {
        val model = demoModel().apply {
            data = JSONObject("""{
              "demo":false,"as_of":"2026-12-07T00:00:00Z","user":{"name":"Aaditya","role":"admin"},
              "kpis":{"capital":"202000","cash":"202000","advances":"0","invested":"0","realized":"0","blocked":"0","payable":"0","receivables":"0","suspense":"0","entitlement":"0","unrealized":"0","applications":2,"allotments":0,"unpriced_holdings":0},
              "people":[
                {"id":"p1","name":"Aaditya","status":"Active","outstanding":"0","pending":"0","blocked":"0"},
                {"id":"p2","name":"Jayendra","status":"Active","outstanding":"0","pending":"0","blocked":"0"},
                {"id":"p3","name":"Prince","status":"Active","outstanding":"0","pending":"0","blocked":"0"}
              ],
              "ipos":[{"id":"ipo1","company":"Matangi Rubber","category":"Mainboard","open_date":"2026-12-01","close_date":"2026-12-03","allotment_date":"2026-12-04","listing_date":"2026-12-08","price_low":"163.00","price":"172.00","lot_size":87,"status":"Allotment Pending"}],
              "applications":[
                {"id":"a1","ipo_id":"ipo1","participant_id":"p1","holder_id":"p1","beneficial_owner_id":"p1","reference":"APP-1","applied_date":"2026-12-03","lots":1,"bid":"172.00","amount":"14964.00","status":"Not Allotted","mandate_status":"Pending","blocked":"0.00","block_confirmed":false,"unblocked":false,"compliance_status":"Pending","allotted_qty":0,"debit":"0.00"},
                {"id":"a2","ipo_id":"ipo1","participant_id":"p2","holder_id":"p2","beneficial_owner_id":"p2","reference":"APP-2","applied_date":"2026-12-03","lots":1,"bid":"172.00","amount":"14964.00","status":"Not Allotted","mandate_status":"Pending","blocked":"0.00","block_confirmed":false,"unblocked":false,"compliance_status":"Pending","allotted_qty":0,"debit":"0.00"}
              ],
              "agreements":[],"investments":[],"trades":[],"settlements":[],"journals":[],"monthly":[],"reconciliation":{"issues":[]}
            }""")
        }
        compose.setContent { LedgerTheme(false) { LedgerApp(model, compose.activity, { it() }, synchronize = false) } }
        compose.onNodeWithTag("home-grid").performScrollToNode(hasText("Not allotted"))
        compose.onNodeWithText("Not allotted").assertIsDisplayed()
        compose.onNodeWithContentDescription("Applications", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("records-list").performScrollToNode(hasText("Applied total"))
        compose.onNodeWithText("Applied total").assertIsDisplayed()
        compose.onNodeWithText("₹29,928.00").assertIsDisplayed()
        compose.onNodeWithText("Blocked in bank").assertIsDisplayed()
        compose.onNodeWithTag("records-list").performScrollToNode(hasText("Mark Completed"))
        compose.onNodeWithText("Mark Completed").assertIsDisplayed()
        compose.onNodeWithTag("records-list").performScrollToNode(hasText("Mark ₹14,964.00 blocked (2)"))
        compose.onNodeWithText("Mark ₹14,964.00 blocked (2)").assertIsDisplayed()
        compose.onNodeWithText("Money unblocked (2)").assertIsDisplayed()
        screenshot("android-applications-overhaul")
        compose.onNodeWithTag("records-list").performScrollToNode(hasText("Add applicants"))
        compose.onNodeWithText("Add applicants").performClick()
        compose.onNodeWithText("Who applied?").assertIsDisplayed()
        compose.onNodeWithText("Select everyone").assertIsDisplayed()
        screenshot("android-add-applicants-sheet")
    }

    @Test fun snapshotIndexResolvesPeopleIposAndReversalsInOnePass() {
        val snapshot = JSONObject("""{
            "kpis": {"capital": "100000", "cash": "85000"},
            "people": [{"id": "p1", "name": "Priya Sharma"}],
            "ipos": [{"id": "i1", "company": "Matangi Rubber"}],
            "applications": [{"id": "a1", "ipo_id": "i1", "participant_id": "p1", "reference": "APP-1"}],
            "agreements": [{"id": "g1", "application_id": "a1", "participant_bps": 4000}],
            "investments": [],
            "trades": [],
            "settlements": [],
            "journals": [
                {"id": "j1", "kind": "Opening Capital", "reference": "OPEN-1", "date": "2026-12-01", "created_at": "2026-12-01T00:00:00Z", "amount": "100000", "lines": [{"account_code": "bank", "signed": "100000"}, {"account_code": "capital", "signed": "-100000"}]},
                {"id": "j2", "kind": "Correction / reversal", "reference": "REV-1", "date": "2026-12-02", "created_at": "2026-12-02T00:00:00Z", "reversal_of": "j1", "amount": "100000", "lines": [{"account_code": "capital", "signed": "100000"}, {"account_code": "bank", "signed": "-100000"}]}
            ],
            "reconciliation": {"issues": []}
        }""")
        val idx = snapshot.toSnapshotIndex()
        org.junit.Assert.assertEquals("Priya Sharma", idx.personName("p1"))
        org.junit.Assert.assertEquals("Matangi Rubber", idx.ipoName("i1"))
        org.junit.Assert.assertEquals(1, idx.appsByIpo["i1"]?.size)
        org.junit.Assert.assertNotNull(idx.agreementsByApp["a1"])
        org.junit.Assert.assertTrue("j1" in idx.reversedJournalIds)
        val records = snapshot.ledgerRecords(idx)
        org.junit.Assert.assertEquals(2, records.size)
        org.junit.Assert.assertTrue(records[0].reversed)
        org.junit.Assert.assertFalse(records[1].reversed)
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
