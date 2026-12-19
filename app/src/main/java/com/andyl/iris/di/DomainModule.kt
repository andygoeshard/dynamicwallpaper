package com.andyl.iris.di

import com.andyl.iris.domain.usecase.contract.AddPackUseCase
import com.andyl.iris.domain.usecase.contract.ApplyDynamicWallpaperUseCase
import com.andyl.iris.domain.usecase.contract.ChangeActivePackUseCase
import com.andyl.iris.domain.usecase.contract.ChangeFirstTimeKeyUseCase
import com.andyl.iris.domain.usecase.contract.DeletePackUseCase
import com.andyl.iris.domain.usecase.contract.DetectTimeOfDayUseCase
import com.andyl.iris.domain.usecase.contract.GetAllPacksUseCase
import com.andyl.iris.domain.usecase.contract.GetFirstTimeKeyUseCase
import com.andyl.iris.domain.usecase.contract.GetWallpaperConfigUseCase
import com.andyl.iris.domain.usecase.contract.InstallPredefinedPackUseCase
import com.andyl.iris.domain.usecase.contract.ResolveWallpaperUseCase
import com.andyl.iris.domain.usecase.contract.SetWallpaperRuleUseCase
import com.andyl.iris.domain.usecase.impl.AddPackUseCaseImpl
import com.andyl.iris.domain.usecase.impl.ApplyDynamicWallpaperUseCaseImpl
import com.andyl.iris.domain.usecase.impl.ChangeActivePackUseCaseImpl
import com.andyl.iris.domain.usecase.impl.ChangeFirsTimeKeyUseCaseImpl
import com.andyl.iris.domain.usecase.impl.DeletePackUseCaseImpl
import com.andyl.iris.domain.usecase.impl.DetectTimeOfDayUseCaseImpl
import com.andyl.iris.domain.usecase.impl.DownloadWallpaperUseCase
import com.andyl.iris.domain.usecase.impl.GetAllPacksUseCaseImpl
import com.andyl.iris.domain.usecase.impl.GetFirstTimeKeyUseCaseImpl
import com.andyl.iris.domain.usecase.impl.GetWallpaperConfigUseCaseImpl
import com.andyl.iris.domain.usecase.impl.InstallPredefinedPackUseCaseImpl
import com.andyl.iris.domain.usecase.impl.ResolveWallpaperUseCaseImpl
import com.andyl.iris.domain.usecase.impl.SetWallpaperConfigUseCaseImpl
import com.andyl.iris.worker.IrisWallpaperWorker
import org.koin.androidx.workmanager.dsl.worker
import org.koin.dsl.factory
import org.koin.dsl.module
import org.koin.dsl.single

val domainModule = module {

    factory<DetectTimeOfDayUseCase> {
        DetectTimeOfDayUseCaseImpl()
    }

    factory<ResolveWallpaperUseCase> {
        ResolveWallpaperUseCaseImpl()
    }

    factory<GetAllPacksUseCase> {
        GetAllPacksUseCaseImpl(
            repository = get()
        )
    }

    factory<ChangeActivePackUseCase> {
        ChangeActivePackUseCaseImpl(
            get()
        )
    }

    factory<AddPackUseCase> {
        AddPackUseCaseImpl(
            get()
        )
    }

    factory<DeletePackUseCase> {
        DeletePackUseCaseImpl(
            get()
        )
    }

    // Must be a singleton so the mutex is shared between the worker and the
    // UI. With `factory`, every caller got a different instance (and mutex),
    // allowing two applies to race and interleave image/video writes.
    single<ApplyDynamicWallpaperUseCase> {
        ApplyDynamicWallpaperUseCaseImpl(
            locationRepository = get(),
            weatherRepository = get(),
            preferencesRepository = get(),
            detectTimeOfDayUseCase = get(),
            resolveWallpaperUseCase = get(),
            wallpaperRepository = get(),
            premiumRepository = get(),
            context = get(),
        )
    }

    factory<SetWallpaperRuleUseCase> {
        SetWallpaperConfigUseCaseImpl(
            userPreferencesRepository = get()
        )
    }

    factory<GetWallpaperConfigUseCase> {
        GetWallpaperConfigUseCaseImpl(get())
    }

    factory<GetFirstTimeKeyUseCase>{
        GetFirstTimeKeyUseCaseImpl(get())
    }

    factory<ChangeFirstTimeKeyUseCase>{
        ChangeFirsTimeKeyUseCaseImpl(get())
    }

    factory<InstallPredefinedPackUseCase> {
        InstallPredefinedPackUseCaseImpl(get(), get(), get(), get(), get(), get())
    }

    single{ DownloadWallpaperUseCase(get(), get()) }

    worker { IrisWallpaperWorker(get(), get(), get(), get()) }
}
