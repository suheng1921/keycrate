/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

/**
 * Asks for a passphrase, optionally with a confirmation field.
 */
public final class PassphraseDialog extends Dialog {

    private final String title;
    private final String message;
    private final boolean confirmRequired;
    private final char[] preset;

    private Text first;
    private Text second;
    private char[] value;

    public PassphraseDialog(Shell parent, String title, String message, boolean confirmRequired, char[] preset) {
        super(parent);
        // Modal to the KeyCrate window only; the workbench keeps working.
        setShellStyle((getShellStyle() & ~SWT.APPLICATION_MODAL) | SWT.PRIMARY_MODAL);
        this.title = title;
        this.message = message;
        this.confirmRequired = confirmRequired;
        this.preset = preset == null ? null : preset.clone();
    }

    /** Returns the entered passphrase or {@code null} when the dialog was cancelled. */
    public char[] value() {
        return value == null ? null : value.clone();
    }

    public static char[] ask(Shell parent, String title, String message, boolean confirmRequired) {
        PassphraseDialog dialog = new PassphraseDialog(parent, title, message, confirmRequired, null);
        if (dialog.open() != IDialogConstants.OK_ID) {
            return null;
        }
        return dialog.value();
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(title);
        shell.setMinimumSize(420, 180);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(2, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Label label = new Label(body, SWT.WRAP);
        label.setText(message);
        GridData labelData = new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1);
        labelData.widthHint = 380;
        label.setLayoutData(labelData);

        first = new Text(body, SWT.BORDER | SWT.PASSWORD);
        first.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        if (preset != null) {
            first.setText(new String(preset));
        }

        if (confirmRequired) {
            second = new Text(body, SWT.BORDER | SWT.PASSWORD);
            second.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        }
        return area;
    }

    @Override
    protected void okPressed() {
        String passphrase = first == null ? "" : first.getText();
        if (passphrase.isEmpty()) {
            MessageDialog.openError(getShell(), title, Messages.passphraseEmpty);
            return;
        }
        if (confirmRequired) {
            String confirmation = second == null ? "" : second.getText();
            if (!passphrase.equals(confirmation)) {
                MessageDialog.openError(getShell(), title, Messages.masterPassphraseMismatch);
                return;
            }
        }
        value = passphrase.toCharArray();
        super.okPressed();
    }
}
