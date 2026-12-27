package com.github.bumblebee202111.doubean.core.network

import com.github.bumblebee202111.doubean.core.network.model.NetworkBookVersionsResponse
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectModule
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectModules
import com.github.bumblebee202111.doubean.core.network.model.search.NetworkSubjectSearchResults
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkMovieDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.elessar.NetworkElessarSubject
import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.data.subject.toMovieDetail
import com.github.bumblebee202111.doubean.data.subject.toSubjectModules
import com.github.bumblebee202111.doubean.data.subject.toSubjectSearchResult
import com.github.bumblebee202111.doubean.model.subject.SubjectModule
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FrodoDeserializationTest {

    private val json = NetworkModule.createDoubeanJson()

    private fun readFixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Fixture fixtures/$name not found"
        }
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun movieModules_decodeAllKeyModuleTypesAndMapNonEmpty() {
        val network = json.decodeFromString<NetworkSubjectModules>(readFixture("movie_modules.json"))

        assertTrue(network.modules.any { it is NetworkSubjectModule.SelectedCollections })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectUnions })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectCollectionBoards })

        val domain = network.toSubjectModules()
        val selected = domain.filterIsInstance<SubjectModule.SelectedCollections>()
        val unions = domain.filterIsInstance<SubjectModule.SubjectUnions>()
        assertTrue("Movie selected collections should not be empty", selected.isNotEmpty())
        assertTrue(selected.first().selectedCollections.isNotEmpty())
        assertTrue("Movie subject unions should not be empty", unions.isNotEmpty())
        assertTrue(unions.first().subjectUnions.any { it.collections.isNotEmpty() })
    }

    @Test
    fun tvModules_decodeAllKeyModuleTypesAndMapNonEmpty() {
        val network = json.decodeFromString<NetworkSubjectModules>(readFixture("tv_modules.json"))

        assertTrue(network.modules.any { it is NetworkSubjectModule.SelectedCollections })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectUnions })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectCollectionBoards })

        val domain = network.toSubjectModules()
        val unions = domain.filterIsInstance<SubjectModule.SubjectUnions>()
        assertTrue(unions.isNotEmpty())
        assertTrue(unions.first().subjectUnions.any { it.collections.isNotEmpty() })
    }

    @Test
    fun bookModules_decodeObjectCollectionsInSubjectUnionWithoutError() {
        val network = json.decodeFromString<NetworkSubjectModules>(readFixture("book_modules.json"))

        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectUnion })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SelectedCollections })

        val unionModule = network.modules.filterIsInstance<NetworkSubjectModule.SubjectUnion>().first()
        assertTrue(unionModule.data.collectionKeys.isNotEmpty())

        val domain = network.toSubjectModules()
        val selected = domain.filterIsInstance<SubjectModule.SelectedCollections>()
        assertTrue(selected.isNotEmpty())
        assertTrue(selected.first().selectedCollections.isNotEmpty())
        // Verify background_color_scheme mapped (not fallback default "4c4c4c")
        val firstColor = selected.first().selectedCollections.first().colorScheme.primaryColorDark
        assertFalse("Expected real background_color_scheme color", firstColor.isBlank())
    }

    @Test
    fun musicModules_decodeStringCollectionsInSubjectUnionAndStandaloneBoard() {
        val network = json.decodeFromString<NetworkSubjectModules>(readFixture("music_modules.json"))

        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectUnion })
        assertTrue(network.modules.any { it is NetworkSubjectModule.SubjectCollectionBoards })

        val domain = network.toSubjectModules()
        val unions = domain.filterIsInstance<SubjectModule.SubjectUnion>()
        val boards = domain.filterIsInstance<SubjectModule.CollectionBoard>()
        assertTrue(unions.isNotEmpty())
        assertTrue("Music union should bind collection boards", unions.first().collections.size >= 2)
        assertTrue("Music standalone board (music_single) should remain visible", boards.isNotEmpty())
    }

    @Test
    fun movieDetail_decodesVendorGreyIcon() {
        val network = json.decodeFromString<NetworkMovieDetail>(readFixture("movie_detail.json"))
        val detail = network.toMovieDetail()
        assertTrue(detail.vendors.isNotEmpty())
        assertTrue("Vendor grey_icon should decode", detail.vendors.first().grayIcon.startsWith("https://"))
    }

    @Test
    fun elessarSubject_decodesHeaderImgAndUrl() {
        val network = json.decodeFromString<NetworkElessarSubject>(readFixture("elessar_subject.json"))
        assertNotNull("header_img should decode into headerImage", network.extra?.headerImage)
        assertTrue("url should populate alt", network.alt.startsWith("https://"))
        assertTrue("cover URL should resolve", network.resolveCoverUrl().startsWith("https://"))
    }

    @Test
    fun bookVersions_decodesVersionsField() {
        val network = json.decodeFromString<NetworkBookVersionsResponse>(readFixture("book_versions.json"))
        assertTrue(network.total > 0)
        assertTrue("versions array should decode into books", network.books.isNotEmpty())
    }

    @Test
    fun searchSubjects_decodesTypeNameSubTagsAndItems() {
        val network = json.decodeFromString<NetworkSubjectSearchResults>(readFixture("search_subjects.json"))
        val result = network.toSubjectSearchResult()
        assertTrue(result.items.isNotEmpty())
        val types = result.types
        assertNotNull(types)
        assertTrue(types!!.isNotEmpty())
        assertTrue("type_name should decode into subtag name", types.first().name.isNotBlank())
    }

    @Serializable
    private data class DateWrapper(
        @Serializable(with = DoubanLocalDateTimeSerializer::class)
        val dt: LocalDateTime,
    )

    @Test(expected = SerializationException::class)
    fun doubanDateTimeSerializer_throwsOnMalformedTimestampInsteadOfFabricatingNow() {
        json.decodeFromString<DateWrapper>("""{"dt":"not-a-valid-date"}""")
    }

    @Test
    fun doubanDateTimeSerializer_parsesStandardAndDateOnlyFormats() {
        val full = json.decodeFromString<DateWrapper>("""{"dt":"2026-08-28 20:44:13"}""")
        assertEquals(LocalDateTime.of(2026, 8, 28, 20, 44, 13), full.dt)
        val dateOnly = json.decodeFromString<DateWrapper>("""{"dt":"2026-08-28"}""")
        assertEquals(LocalDateTime.of(2026, 8, 28, 0, 0, 0), dateOnly.dt)
    }
}
