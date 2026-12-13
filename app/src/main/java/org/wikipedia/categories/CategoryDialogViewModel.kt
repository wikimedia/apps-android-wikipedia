package org.wikipedia.categories

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wikipedia.Constants
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.page.PageTitle
import org.wikipedia.util.Resource
import org.wikipedia.util.log.L

class CategoryDialogViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    val pageTitle = savedStateHandle.get<PageTitle>(Constants.ARG_TITLE)!!

    private val _uiState = MutableStateFlow<Resource<List<PageTitle>>>(Resource.Loading())
    val uiState = _uiState.asStateFlow()

    init {
        fetchCategories()
    }

    private fun fetchCategories() {
        viewModelScope.launch(CoroutineExceptionHandler { _, throwable ->
            L.e(throwable)
            _uiState.value = Resource.Error(throwable)
        }) {
            val response = ServiceFactory.get(pageTitle.wikiSite).getCategories(pageTitle.prefixedText)
            val titles = response.query?.pages?.map { page ->
                PageTitle(page.title, pageTitle.wikiSite).also {
                    it.displayText = page.displayTitle(pageTitle.wikiSite.languageCode)
                }
            }.orEmpty()
            _uiState.value = Resource.Success(titles)
        }
    }
}
