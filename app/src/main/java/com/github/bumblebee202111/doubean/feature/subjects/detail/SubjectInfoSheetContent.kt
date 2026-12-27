package com.github.bumblebee202111.doubean.feature.subjects.detail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.R
import com.github.bumblebee202111.doubean.model.subject.BookDetail
import com.github.bumblebee202111.doubean.model.subject.MovieDetail
import com.github.bumblebee202111.doubean.model.subject.MusicDetail
import com.github.bumblebee202111.doubean.model.subject.SubjectDetail
import com.github.bumblebee202111.doubean.model.subject.TvDetail
import com.github.bumblebee202111.doubean.ui.component.DoubeanHorizontalDivider

private data class SubjectMetaRow(
    @StringRes val labelResId: Int,
    val value: String,
)

@Composable
internal fun SubjectInfoSheetContent(
    subject: SubjectDetail,
    modifier: Modifier = Modifier,
) {
    val rows = remember(subject) { buildMetaRows(subject) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.subject_info_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )

        if (rows.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    rows.forEachIndexed { index, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(row.labelResId),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(104.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = row.value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < rows.lastIndex) {
                            DoubeanHorizontalDivider()
                        }
                    }
                }
            }
        }

        if (subject.intro.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.subject_module_title_intro),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subject.intro.trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun buildMetaRows(subject: SubjectDetail): List<SubjectMetaRow> = buildList {
    fun addIfNotEmpty(@StringRes labelResId: Int, values: List<String>, separator: String = " / ") {
        val joined = values.filter { it.isNotBlank() }.joinToString(separator)
        if (joined.isNotEmpty()) add(SubjectMetaRow(labelResId, joined))
    }

    fun addIfNotBlank(@StringRes labelResId: Int, value: String?) {
        if (!value.isNullOrBlank()) add(SubjectMetaRow(labelResId, value))
    }

    when (subject) {
        is MovieDetail -> {
            addIfNotBlank(R.string.subject_info_original_title, subject.originalTitle)
            addIfNotEmpty(R.string.subject_info_directors, subject.directorNames)
            addIfNotEmpty(R.string.subject_info_actors, subject.actorNames)
            addIfNotEmpty(R.string.subject_info_genres, subject.genres)
            addIfNotEmpty(R.string.subject_info_countries, subject.countries)
            addIfNotEmpty(R.string.subject_info_pubdate, subject.pubdate)
            addIfNotEmpty(R.string.subject_info_durations, subject.durations)
        }

        is TvDetail -> {
            addIfNotBlank(R.string.subject_info_original_title, subject.originalTitle)
            addIfNotEmpty(R.string.subject_info_directors, subject.directorNames)
            addIfNotEmpty(R.string.subject_info_actors, subject.actorNames)
            addIfNotEmpty(R.string.subject_info_genres, subject.genres)
            addIfNotEmpty(R.string.subject_info_countries, subject.countries)
            addIfNotEmpty(R.string.subject_info_languages, subject.languages)
            addIfNotEmpty(R.string.subject_info_pubdate, subject.pubdate)
            if (subject.episodesCount > 0) {
                add(SubjectMetaRow(R.string.subject_info_episodes, "${subject.episodesCount} 集"))
            }
            addIfNotEmpty(R.string.subject_info_durations, subject.durations)
        }

        is BookDetail -> {
            addIfNotBlank(R.string.subject_info_subtitle, subject.subtitle)
            addIfNotEmpty(R.string.subject_info_authors, subject.author)
            addIfNotEmpty(R.string.subject_info_translators, subject.translator)
            addIfNotEmpty(R.string.subject_info_press, subject.press)
            addIfNotEmpty(R.string.subject_info_producers, subject.producers)
            addIfNotEmpty(R.string.subject_info_pubdate, subject.pubdate)
            addIfNotEmpty(R.string.subject_info_pages, subject.pages)
        }

        is MusicDetail -> {
            addIfNotEmpty(R.string.subject_info_singers, subject.singer)
            addIfNotEmpty(R.string.subject_info_genres, subject.genres)
            addIfNotEmpty(R.string.subject_info_pubdate, subject.pubdate)
            addIfNotEmpty(R.string.subject_info_tracks, subject.tracks, separator = "\n")
        }
    }
}
