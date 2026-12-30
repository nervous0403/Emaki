package com.emaki.app.di

import com.emaki.app.lock.BiometricAppLockAuthenticator
import com.emaki.domain.security.AppLockAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppSecurityModule {
    @Provides
    @Singleton
    fun provideAppLockAuthenticator(
        impl: BiometricAppLockAuthenticator,
    ): AppLockAuthenticator = impl
}
