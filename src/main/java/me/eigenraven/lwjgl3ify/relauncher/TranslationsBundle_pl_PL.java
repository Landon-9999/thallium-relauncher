package me.eigenraven.lwjgl3ify.relauncher;

public class TranslationsBundle_pl_PL extends TranslationsBundle {

    @Override
    protected Object[][] getContents() {
        return new Object[][] {
            // spotless:off
            { KEY_CANCEL, "Anuluj" },
            { KEY_PROGRESS_DOWNLOADING_HEADER, "Ściąganie bibliotek Thallium Relauncher..." },

            { KEY_SETTINGS_HEADER, "Thallium Relauncher" },
            { KEY_JAVA_SETUP_HEADING, "Wymagana jest Java 21 lub nowsza" },
            { KEY_JAVA_SETUP_DESCRIPTION, "Zainstaluj Amazon Corretto 25 dla tej instancji bez zmieniania systemowej Javy albo wybierz już zainstalowaną Javę." },
            { KEY_JAVA_SETUP_INSTALL, "Zainstaluj Javę 25" },
            { KEY_JAVA_SETUP_CHOOSE, "Wybierz zainstalowaną Javę" },
            { KEY_JAVA_SETUP_PICKER, "Wybierz katalog instalacji lub plik wykonywalny Javy" },
            { KEY_JAVA_SETUP_CHECKING, "Sprawdzanie wybranej instalacji Javy…" },
            { KEY_JAVA_SETUP_INVALID, "Wybierz działającą instalację Javy 21 lub nowszej." },
            { KEY_JAVA_SETUP_CONNECTING, "Łączenie z serwerem Amazon Corretto…" },
            { KEY_JAVA_SETUP_EXTRACTING, "Rozpakowywanie i sprawdzanie Javy…" },
            { KEY_JAVA_SETUP_BYTES, "%s / %s bajtów" },
            { KEY_JAVA_SETUP_BYTES_UNKNOWN, "Pobrano %s bajtów" },
            { KEY_JAVA_SETUP_CANCELLING, "Anulowanie instalacji…" },
            { KEY_JAVA_SETUP_CANCELLED, "Anulowano instalację." },
            { KEY_JAVA_SETUP_FAILED, "Nie można zainstalować Javy 25: %s" },
            { KEY_JAVA_SETUP_SELECTION_FAILED, "Nie można wybrać Javy: %s" },
            { KEY_JAVA_SETUP_MANUAL, "Pobierz Javę ręcznie" },
            { KEY_JAVA_SETUP_URL, "Otwórz ten adres w przeglądarce: %s" },
            { KEY_REFRESH, "Odśwież" },
            { KEY_ADD_JAVA, "Dodaj" },
            { KEY_RUN_GAME, "Uruchom" },
            { KEY_JAVA_EXECUTABLE, "Instalacja Javy (wymagana Java 21 lub nowsza, zalecana Java 25)" },
            { KEY_MIN_MOD_JAVA, "Minimalna wersja Javy wymagana przez twoje mody: %s" },
            { KEY_TAB_BASIC, "Podstawowe" },
            { KEY_TAB_ADVANCED, "Zaawansowane" },
            { KEY_JAVA_OPTIONS, "Opcje Javy: " },
            { KEY_MIN_MEMORY_MB, "Minimalna pamięć [MB]" },
            { KEY_MAX_MEMORY_MB, "Maksymalna pamięć [MB]" },
            { KEY_GARBAGE_COLLECTOR, "Odśmiecacz pamięci" },
            { KEY_CUSTOM_OPTIONS, "Własne opcje" },
            { KEY_SKIP_IN_FUTURE, "Pomiń to okno ustawień w przyszłości" },

            { KEY_FORWARD_LOGS, "Przekaż konsolę gry do programu uruchamiającego (zużywa więcej pamięci)" },
            { KEY_FORWARD_LOGS_TIP, "Wymaga podtrzymania istniejącej instancji Javy równolegle z nową instancją Javy. Bez zmniejszenia alokacji pamięci w programie uruchamiającym może zużyć podwojoną ilość pamięci, lub więcej." },
            { KEY_SHOW_LOG_WINDOW, "Pokaż graficzne okno dziennika" },
            { KEY_DEDUPLICATE_JVM_OPTIONS, "Usuwaj powtórzone opcje JVM" },
            { KEY_RECORD_JFR, "Nagrywaj Java Flight Recorder (JFR)" },
            { KEY_ALLOW_DEBUGGER, "Pozwól na dołączanie debugera" },
            { KEY_WAIT_FOR_DEBUGGER, "Poczekaj na debugera" },
            { KEY_MIXIN_DEBUG, "Mixin: Debugowanie" },
            { KEY_MIXIN_EXPORT_CLASSES, "Mixin: Eksportuj klasy" },
            { KEY_MIXIN_COUNT_INJECTIONS, "Mixin: Policz modyfikacje" },
            { KEY_FML_DEBUG_AT, "FML: Debuguj transformatory dostępu (AT)" },
            { KEY_RFB_DUMP_CLASSES, "RFB: Zapisz wczytywane klasy" },
            { KEY_RFB_DUMP_CLASSES_PER_TRANSFORMER, "RFB: Zapisz wczytywane klasy dla każdego transformatora" },
            { KEY_PREVIEW_JAVA_OPTS, "Podgląd opcji Javy" },
            // spotless:on
        };
    }
}
