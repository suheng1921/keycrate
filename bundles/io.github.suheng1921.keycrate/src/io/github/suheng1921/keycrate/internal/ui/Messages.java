/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import org.eclipse.osgi.util.NLS;

/**
 * Nationalised strings of the KeyCrate UI.
 * <p>
 * Translations live next to the bundle manifest as {@code messages.properties} (English) and
 * {@code messages_<locale>.properties}. Add a field here and a key in both files.
 * </p>
 */
public final class Messages extends NLS {

    private static final String BUNDLE_NAME = "messages"; //$NON-NLS-1$

    public static String dialogTitle;
    public static String dialogStatus;
    public static String columnName;
    public static String columnDriver;
    public static String columnUrl;
    public static String columnUser;
    public static String columnPassword;
    public static String buttonReveal;
    public static String buttonHide;
    public static String buttonRefresh;
    public static String buttonCopy;
    public static String buttonExport;
    public static String buttonImport;
    public static String buttonBatchPassword;
    public static String buttonMasterPassword;
    public static String buttonClose;
    public static String passwordMask;
    public static String passwordNotSaved;
    public static String passwordIntegrated;
    public static String revealConfirmTitle;
    public static String revealConfirmMessage;
    public static String errorTitle;
    public static String errorRead;
    public static String errorNoSelection;
    public static String errorCopy;
    public static String errorExport;
    public static String errorImport;
    public static String errorTitleNotEmpty;
    public static String masterTitle;
    public static String masterEnabledInfo;
    public static String masterDisabledInfo;
    public static String masterEnable;
    public static String masterChange;
    public static String masterDisable;
    public static String masterPassphrase;
    public static String masterCurrentPassphrase;
    public static String masterNewPassphrase;
    public static String masterConfirmPassphrase;
    public static String masterVerifyTitle;
    public static String masterVerifyMessage;
    public static String masterWrongPassphrase;
    public static String masterTooShort;
    public static String masterPassphraseMismatch;
    public static String exportTitle;
    public static String exportFormat;
    public static String exportIncludePasswords;
    public static String exportSelected;
    public static String exportAll;
    public static String exportTarget;
    public static String exportChooseFile;
    public static String exportDone;
    public static String exportClipboard;
    public static String exportClipboardCsv;
    public static String exportClipboardJson;
    public static String exportOverwriteTitle;
    public static String exportOverwriteMessage;
    public static String exportDoneAskOpen;
    public static String errorNoTarget;
    public static String errorOpenFolder;
    public static String importTitle;
    public static String importFile;
    public static String importBrowse;
    public static String importStrategy;
    public static String importPreview;
    public static String importResult;
    public static String importAction;
    public static String importReason;
    public static String importCreate;
    public static String importUpdate;
    public static String importSkip;
    public static String importNoRows;
    public static String batchTitle;
    public static String batchMessage;
    public static String batchNoEligible;
    public static String batchDone;
    public static String batchNewPassword;
    public static String batchConfirmPassword;
    public static String batchPasswordMismatch;
    public static String batchStrengthHint;
    public static String batchStrengthWeak;
    public static String batchStrengthMedium;
    public static String batchStrengthStrong;
    public static String passphraseTitle;
    public static String passphraseMessage;
    public static String passphraseEmpty;
    public static String buttonOk;
    public static String buttonCancel;

    static {
        NLS.initializeMessages(BUNDLE_NAME, Messages.class);
    }

    private Messages() {
    }

    /** Formats a message with placeholders ({@code {0}}, {@code {1}}, ...). */
    public static String format(String message, Object... arguments) {
        return java.text.MessageFormat.format(message, arguments);
    }
}
