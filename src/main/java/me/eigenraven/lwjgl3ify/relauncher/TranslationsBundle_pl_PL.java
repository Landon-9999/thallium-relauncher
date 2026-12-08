package me.eigenraven.lwjgl3ify.relauncher;

public class TranslationsBundle_pl_PL extends TranslationsBundle {

    @Override
    protected Object[][] getContents() {
        return new Object[][] {
            // spotless:off
            { KEY_CANCEL, "Anuluj" },
            { KEY_PROGRESS_DOWNLOADING_HEADER, "Ściąganie bibliotek Thallium Relauncher..." },

            { KEY_SETTINGS_HEADER, "Thallium Relauncher" },
            { KEY_WELCOME_TITLE, "Thallium Relauncher" },
            { KEY_WELCOME_DESCRIPTION, "Thallium Relauncher uruchamia tę instancję Minecrafta przy użyciu nowej wersji Javy i biblioteki LWJGL 3. Wybierz „Uruchom”, aby zagrać, lub „Zaawansowane”, aby zmienić Javę, przydział pamięci i inne ustawienia." },
            { KEY_WELCOME_SETTINGS_DESCRIPTION, "Thallium Relauncher uruchamia tę instancję Minecrafta przy użyciu nowej wersji Javy i biblioteki LWJGL 3. Wybierz „Ustawienia”, aby sprawdzić wersję Javy i przydział pamięci przed uruchomieniem gry." },
            { KEY_WELCOME_SETTINGS, "Ustawienia" },
            { KEY_WELCOME_LAUNCH, "Uruchom" },
            { KEY_WELCOME_ADVANCED, "Zaawansowane" },
            { KEY_WELCOME_LAUNCHING, "Sprawdzanie ustawień uruchamiania..." },
            { KEY_WELCOME_REVIEW_TITLE, "Sprawdź ustawienia pamięci" },
            { KEY_WELCOME_REVIEW_PROMPT, "Mimo to uruchomić grę z tymi ustawieniami?" },
            { KEY_JAVA_SETUP_HEADING, "Wymagana jest Java 21 lub nowsza" },
            { KEY_JAVA_SETUP_DESCRIPTION, "Zainstaluj Amazon Corretto 25 raz dla wszystkich swoich instancji z Thallium albo wybierz istniejącą instalację Javy. Systemowa Java pozostanie bez zmian." },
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
            { KEY_SKIP_IN_FUTURE, "Pomijaj powitanie i ustawienia przy kolejnych uruchomieniach" },
            { KEY_SKIP_DESCRIPTION, "Minecraft użyje zapisanych ustawień bez wyświetlania obu okien." },
            { KEY_SKIP_RESTORE, "Aby ponownie wyświetlić ustawienia, w pliku config/thalliumrelauncher.json ustaw hideSettingsOnLaunch na false." },
            { KEY_SKIP_RESTORE_PACK, "Aby ponownie wyświetlić ustawienia, w pliku config/thalliumrelauncher.json ustaw obie opcje, hideSettingsOnLaunch i skipWelcomeAfterFirstSuccessfulLaunch, na false." },
            { KEY_SKIP_CONFIRM, "Pomijać oba okna przy kolejnych uruchomieniach?" },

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
