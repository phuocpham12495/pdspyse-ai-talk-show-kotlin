package com.phuocpham.pdspyseaitalkshow.di

import com.phuocpham.pdspyseaitalkshow.data.remote.SupabaseClientProvider
import com.phuocpham.pdspyseaitalkshow.data.repository.AuthRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.EpisodeRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.FeedRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.GeneratorRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.PersonaRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.ProfileRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient = SupabaseClientProvider.client

    @Provides
    @Singleton
    fun provideAuthRepository(client: SupabaseClient): AuthRepository =
        AuthRepository(client)

    @Provides
    @Singleton
    fun provideProfileRepository(client: SupabaseClient): ProfileRepository =
        ProfileRepository(client)

    @Provides
    @Singleton
    fun providePersonaRepository(client: SupabaseClient): PersonaRepository =
        PersonaRepository(client)

    @Provides
    @Singleton
    fun provideEpisodeRepository(client: SupabaseClient): EpisodeRepository =
        EpisodeRepository(client)

    @Provides
    @Singleton
    fun provideGeneratorRepository(client: SupabaseClient): GeneratorRepository =
        GeneratorRepository(client)

    @Provides
    @Singleton
    fun provideFeedRepository(client: SupabaseClient): FeedRepository =
        FeedRepository(client)
}
