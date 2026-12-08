package com.example.ui.home

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ChromaCutDatabase
import com.example.data.ProjectEntity
import com.example.data.ProjectRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SampleMediaPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val drawableRes: Int
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(
        ChromaCutDatabase.getInstance(application).projectDao()
    )

    val projects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val samplePhotos: List<SampleMediaPreset> = listOf(
        SampleMediaPreset(
            id = "alpine_sunset",
            title = "Alpine Sunset",
            subtitle = "HDR Landscape • 4:3",
            drawableRes = R.drawable.img_sample_sunset
        ),
        SampleMediaPreset(
            id = "tokyo_neon",
            title = "Rainy Alley Neon",
            subtitle = "Night Street • 4:3",
            drawableRes = R.drawable.img_sample_neon
        )
    )

    fun drawableUri(@DrawableRes resId: Int): String {
        val ctx = getApplication<Application>()
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(ctx.packageName)
            .appendPath(resId.toString())
            .build()
            .toString()
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
        }
    }
}
