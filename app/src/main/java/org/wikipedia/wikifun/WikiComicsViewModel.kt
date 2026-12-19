package org.wikipedia.wikifun

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class WikiComicsViewModel : ViewModel() {
    private val _series = MutableStateFlow(WikiComics.series)
    val series = _series.asStateFlow()
}
