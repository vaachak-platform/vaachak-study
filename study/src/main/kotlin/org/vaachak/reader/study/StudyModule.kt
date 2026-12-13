package org.vaachak.reader.study

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.ProfileRepository
import org.vaachak.study.core.StudyDatabase
import org.vaachak.study.core.StudyPreferences
import org.vaachak.study.core.vault.ProtectedNotesFactory
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StudyModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): StudyDatabase = StudyDatabase.open(context)

    @Provides
    @Singleton
    fun profiles(database: StudyDatabase): ProfileRepository = ProfileRepository(database.profiles())

    @Provides
    @Singleton
    fun library(database: StudyDatabase, @ApplicationContext context: Context): LibraryRepository =
        LibraryRepository(database, context, Dispatchers.IO)

    @Provides
    @Singleton
    fun notesFactory(database: StudyDatabase, library: LibraryRepository): ProtectedNotesFactory =
        ProtectedNotesFactory(database, library, Dispatchers.IO)

    @Provides
    @Named("learning-import")
    fun learningImportDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context): StudyPreferences = StudyPreferences(context)
}
