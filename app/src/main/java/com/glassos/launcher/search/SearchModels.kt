package com.glassos.launcher.search

import android.content.Intent
import androidx.compose.runtime.Immutable
import com.glassos.launcher.data.AppShortcutItem

enum class HitKind(val title: String) {
    ACTION("Acciones"),
    CONTACT("Contactos"),
    MUSIC("Música"),
    SHORTCUT("Dentro de tus apps"),
    EVENT("Agenda"),
    SETTING("Ajustes del teléfono")
}

enum class HitSymbol { ALARM, TIMER, TORCH, PHONE, EVENT, SETTING, MUSIC, TRANSLATE }

@Immutable
sealed interface HitIcon {
    data class App(val packageName: String) : HitIcon
    data class Symbol(val symbol: HitSymbol) : HitIcon
    data class Person(val name: String, val photoUri: String?) : HitIcon
}

@Immutable
sealed interface HitAction {
    /** Tries each in turn: not every phone has every screen. */
    data class Open(val intents: List<Intent>) : HitAction {
        constructor(vararg intents: Intent) : this(intents.toList())
    }

    data class Shortcut(val item: AppShortcutItem) : HitAction
    data object ToggleTorch : HitAction
}

enum class HitButtonKind { CALL, MESSAGE, WHATSAPP }

@Immutable
data class HitButton(val kind: HitButtonKind, val action: HitAction)

@Immutable
data class SearchHit(
    val id: String,
    val kind: HitKind,
    val title: String,
    val subtitle: String,
    val score: Int,
    val icon: HitIcon,
    val action: HitAction,
    val buttons: List<HitButton> = emptyList()
)

/** What the user allowed Spotlight to look into, besides apps. All of it stays on the phone. */
@Immutable
data class SearchSources(val contacts: Boolean, val calendar: Boolean, val music: Boolean)

/** An app that can be searched from here, already with the words typed. */
@Immutable
data class SearchPlace(val name: String, val packageName: String?, val open: List<Intent>)
