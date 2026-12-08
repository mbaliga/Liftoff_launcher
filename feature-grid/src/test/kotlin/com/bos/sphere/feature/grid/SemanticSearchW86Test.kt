package com.bos.sphere.feature.grid

import android.content.ComponentName
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bos.sphere.core.data.AppEntry
import com.bos.sphere.feature.search.AppSearch
import com.bos.sphere.feature.search.SemanticCategories
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Wave 86: Radar's "Semantic search" toggle - searching "uber" also offers Ola, Rapido and the other ride-hailing apps that are installed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SemanticSearchW86Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun app(pkg: String, label: String) = AppEntry(pkg, ComponentName(pkg, "$pkg.Main"), label, Process.myUserHandle()) { null }

    private val apps = listOf(
        app("com.ubercab", "Uber"),
        app("com.olacabs.customer", "Ola"),
        app("in.swiggy.android", "Swiggy"),
        app("com.application.zomato", "Zomato"),
        app("demo.notes", "Notes"),
    )

    @Before fun setUp() {
        com.bos.sphere.core.design.L10n.setLanguage("en")
        AppSearch.appContext = rule.activity.applicationContext
    }

    @After fun tearDown() {
        AppSearch.semanticSearchOn = false
        AppSearch.appContext = null
    }

    @Test fun categoryForKnowsTheRideHailingAndFoodDeliveryAliases() {
        assertEquals("ride_hailing", SemanticCategories.categoryFor("uber")?.id)
        assertEquals("ride_hailing", SemanticCategories.categoryFor("ola")?.id)
        assertEquals("ride_hailing", SemanticCategories.categoryFor("rapido")?.id)
        assertEquals("food_delivery", SemanticCategories.categoryFor("swiggy")?.id)
        assertNull(SemanticCategories.categoryFor("notes"))
    }

    @Test fun offSearchingUberFindsOnlyUber() {
        AppSearch.semanticSearchOn = false
        val keys = AppSearch.rank(apps, "uber").map { it.packageName }
        assertTrue("com.ubercab" in keys)
        assertTrue("com.olacabs.customer" !in keys)
    }

    @Test fun onSearchingUberAlsoOffersOla() {
        AppSearch.semanticSearchOn = true
        val keys = AppSearch.rank(apps, "uber").map { it.packageName }
        assertTrue("com.ubercab" in keys)
        assertTrue("com.olacabs.customer" in keys)
        assertTrue("in.swiggy.android" !in keys)
    }

    @Test fun onSearchingSwiggyAlsoOffersZomatoButNotRideHailing() {
        AppSearch.semanticSearchOn = true
        val keys = AppSearch.rank(apps, "swiggy").map { it.packageName }
        assertTrue("in.swiggy.android" in keys)
        assertTrue("com.application.zomato" in keys)
        assertTrue("com.ubercab" !in keys)
    }

    @Test fun onAnUnrelatedQueryIsUnaffected() {
        AppSearch.semanticSearchOn = true
        val keys = AppSearch.rank(apps, "notes").map { it.packageName }
        assertEquals(listOf("demo.notes"), keys)
    }
}
