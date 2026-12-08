package example.nucleus.di

import example.nucleus.data.repository.ThemeConfigRepository
import org.koin.dsl.module

val themeModule = module {
    single { ThemeConfigRepository(get(), get()) }
}