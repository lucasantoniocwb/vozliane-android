// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
plugins {
    id("com.android.application") version "9.4.1" apply false
    // O AGP 9 compila Kotlin sozinho; esta linha so fixa a versao do compilador.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
}
