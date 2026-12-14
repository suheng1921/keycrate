/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.internal.core.MasterPasswordService;
import io.github.suheng1921.keycrate.internal.util.SecretBox;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;

/**
 * Sets, changes or removes the optional master password.
 * <p>
 * There is no "unlock" or "lock now" action: the settings window verifies the master password once
 * and keeps that answer for its own lifetime, so this dialog only manages the stored verifier.
 * </p>
 */
public final class MasterPasswordDialog extends Dialog {

    private static final int ID_PRIMARY = 1001;
    private static final int ID_DISABLE = 1004;

    private final MasterPasswordService master;
    private final Runnable onChanged;
    private Label info;

    /**
     * @param onChanged invoked after the master password was set, changed or removed, so the caller
     *                  can drop any "already verified" flag it keeps for the current window
     */
    public MasterPasswordDialog(Shell parent, MasterPasswordService master, Runnable onChanged) {
        super(parent);
        // Modal to the KeyCrate window only; the workbench keeps working.
        setShellStyle((getShellStyle() & ~SWT.APPLICATION_MODAL) | SWT.PRIMARY_MODAL);
        this.master = master;
        this.onChanged = onChanged;
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(Messages.masterTitle);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(1, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        info = new Label(body, SWT.WRAP);
        GridData infoData = new GridData(SWT.FILL, SWT.TOP, true, false);
        infoData.widthHint = 440;
        info.setLayoutData(infoData);
        updateInfo();
        return area;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, ID_PRIMARY, Messages.masterEnable, false);
        createButton(parent, ID_DISABLE, Messages.masterDisable, false);
        createButton(parent, IDialogConstants.CLOSE_ID, Messages.buttonClose, true);
        refreshButtons();
    }

    @Override
    protected void buttonPressed(int buttonId) {
        if (buttonId == ID_PRIMARY) {
            setOrChange();
            return;
        }
        if (buttonId == ID_DISABLE) {
            remove();
            return;
        }
        if (buttonId == IDialogConstants.CLOSE_ID) {
            setReturnCode(IDialogConstants.CANCEL_ID);
            close();
            return;
        }
        super.buttonPressed(buttonId);
    }

    @Override
    protected void cancelPressed() {
        setReturnCode(IDialogConstants.CANCEL_ID);
        close();
    }

    private void setOrChange() {
        if (master.isEnabled()) {
            change();
        } else {
            createMasterPassword();
        }
    }

    private void createMasterPassword() {
        char[] passphrase = PassphraseDialog.ask(getShell(), Messages.masterTitle, Messages.masterNewPassphrase, true);
        if (passphrase == null) {
            return;
        }
        try {
            if (passphrase.length < MasterPasswordService.minimumLength()) {
                MessageDialog.openError(getShell(), Messages.masterTitle,
                        Messages.format(Messages.masterTooShort, MasterPasswordService.minimumLength()));
                return;
            }
            master.enable(passphrase);
            afterChange();
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.masterTitle, e.getMessage());
        } finally {
            SecretBox.wipe(passphrase);
        }
    }

    private void change() {
        char[] current = PassphraseDialog.ask(getShell(), Messages.masterTitle, Messages.masterCurrentPassphrase, false);
        if (current == null) {
            return;
        }
        try {
            master.verify(current);
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.masterTitle, Messages.masterWrongPassphrase);
            return;
        }
        char[] next = null;
        try {
            next = PassphraseDialog.ask(getShell(), Messages.masterTitle, Messages.masterNewPassphrase, true);
            if (next == null) {
                return;
            }
            if (next.length < MasterPasswordService.minimumLength()) {
                MessageDialog.openError(getShell(), Messages.masterTitle,
                        Messages.format(Messages.masterTooShort, MasterPasswordService.minimumLength()));
                return;
            }
            master.change(current, next);
            afterChange();
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.masterTitle, e.getMessage());
        } finally {
            SecretBox.wipe(current);
            SecretBox.wipe(next);
        }
    }

    private void remove() {
        if (!master.isEnabled()) {
            return;
        }
        char[] current = PassphraseDialog.ask(getShell(), Messages.masterTitle, Messages.masterCurrentPassphrase, false);
        if (current == null) {
            return;
        }
        try {
            master.disable(current);
            afterChange();
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.masterTitle, Messages.masterWrongPassphrase);
        } finally {
            SecretBox.wipe(current);
        }
    }

    private void afterChange() {
        if (onChanged != null) {
            onChanged.run();
        }
        updateInfo();
        refreshButtons();
    }

    private void refreshButtons() {
        boolean enabled = master.isEnabled();
        Button primary = getButton(ID_PRIMARY);
        if (primary != null && !primary.isDisposed()) {
            primary.setText(enabled ? Messages.masterChange : Messages.masterEnable);
        }
        Button remove = getButton(ID_DISABLE);
        if (remove != null && !remove.isDisposed()) {
            remove.setEnabled(enabled);
        }
    }

    private void updateInfo() {
        if (info == null || info.isDisposed()) {
            return;
        }
        String state = master.isEnabled() ? Messages.masterEnabledInfo : Messages.masterDisabledInfo;
        info.setText(state + "\n" + master.file());
    }
}
