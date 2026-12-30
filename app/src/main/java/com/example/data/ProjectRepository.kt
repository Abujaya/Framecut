package com.example.data

import com.example.model.VideoProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProjectRepository(
    private val projectDao: ProjectDao,
) {
    val projects: Flow<List<VideoProject>> = projectDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getProject(id: String): VideoProject? =
        projectDao.getById(id)?.toDomain()

    suspend fun saveProject(project: VideoProject) {
        projectDao.upsert(project.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteProject(id: String) {
        projectDao.deleteById(id)
    }

    suspend fun duplicateProject(project: VideoProject): VideoProject {
        val now = System.currentTimeMillis()
        val copy = project.copy(
            id = java.util.UUID.randomUUID().toString(),
            title = "${project.title} Copy",
            createdAt = now,
            updatedAt = now,
        )
        projectDao.upsert(copy.toEntity())
        return copy
    }
}
