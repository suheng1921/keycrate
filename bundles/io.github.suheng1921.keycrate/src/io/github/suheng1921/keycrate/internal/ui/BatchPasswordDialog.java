/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.internal.core.ConnectionRepository;
import io.github.suheng1921.keycrate.internal.core.DBeaverCredentialReader;
import io.github.suheng1921.keycrate.internal.util.PasswordStrength;
import io.github.suheng1921.keycrate.internal.util.SecretBox;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;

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

import org.jkiss.dbeaver.model.DBPDataSourceContainer;

/**
 * Sets the same password for several connections. Only the stored definition is changed; DBeaver
 * uses the new password the next time the connection is opened.
 * <p>
 * The password strength is shown as advice only: any non-empty password is accepted, because the
 * value may be dictated by a database the user does not control.
 * </p>
 */
public final class BatchPasswordDialog extends Dialog {

    private final List<ConnectionSnapshot> targets;
    private final ConnectionRepository repository = new ConnectionRepository();
    private final DBeaverCredentialReader reader = new DBeaverCredentialReader();

    private Text password;
    private Text confirmation;
    private Label strength;
    private int updated;

    public BatchPasswordDialog(Shell parent, List<ConnectionSnapshot> targets) {
        super(parent);
        // Modal to the KeyCrate window only; the workbench keeps working.
        setShellStyle((getShellStyle() & ~SWT.APPLICATION_MODAL) | SWT.PRIMARY_MODAL);
        this.targets = targets;
    }

    /**
     * The connections a batch password change may rewrite: only those where DBeaver holds a
     * password today. Connections that authenticate another way (the bundled sample, integrated
     * authentication, trust/Kerberos logins) are left untouched, so a bulk edit can never turn them
     * into connections with a stored secret.
     *
     * @param rows candidates in display order
     * @return the eligible rows, in the same order; never the same list instance
     */
    public static List<ConnectionSnapshot> eligibleForBatch(List<ConnectionSnapshot> rows) {
        List<ConnectionSnapshot> eligible = new ArrayList<>();
        if (rows == null) {
            return eligible;
        }
        for (ConnectionSnapshot row : rows) {
            if (row != null && row.hasStoredPassword()) {
                eligible.add(row);
            }
        }
        return eligible;
    }

    /** Number of connections whose password was changed. */
    public int updatedCount() {
        return updated;
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(Messages.batchTitle);
        shell.setMinimumSize(460, 240);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(2, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Label message = new Label(body, SWT.WRAP);
        message.setText(Messages.format(Messages.batchMessage, targets.size()));
        GridData messageData = new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1);
        messageData.widthHint = 420;
        message.setLayoutData(messageData);

        Label label = new Label(body, SWT.NONE);
        label.setText(Messages.batchNewPassword);
        password = new Text(body, SWT.BORDER | SWT.PASSWORD);
        password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Label confirmLabel = new Label(body, SWT.NONE);
        confirmLabel.setText(Messages.batchConfirmPassword);
        confirmation = new Text(body, SWT.BORDER | SWT.PASSWORD);
        confirmation.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        strength = new Label(body, SWT.WRAP);
        strength.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
        updateStrength();

        password.addModifyListener(event -> updateStrength());
        return area;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.OK_ID, Messages.buttonOk, true);
        createButton(parent, IDialogConstants.CANCEL_ID, Messages.buttonCancel, false);
    }

    /** Shows the advisory rating; never blocks the dialog. */
    private void updateStrength() {
        if (strength == null || strength.isDisposed()) {
            return;
        }
        String rating = switch (PasswordStrength.of(password.getText())) {
            case WEAK -> Messages.batchStrengthWeak;
            case MEDIUM -> Messages.batchStrengthMedium;
            case STRONG -> Messages.batchStrengthStrong;
        };
        strength.setText(Messages.format(Messages.batchStrengthHint, rating));
    }

    @Override
    protected void okPressed() {
        String value = password.getText();
        if (value.isEmpty()) {
            MessageDialog.openError(getShell(), Messages.batchTitle, Messages.passphraseEmpty);
            return;
        }
        if (!value.equals(confirmation.getText())) {
            MessageDialog.openError(getShell(), Messages.batchTitle, Messages.batchPasswordMismatch);
            return;
        }
        char[] secret = value.toCharArray();
        try {
            Map<String, ConnectionSnapshot> current = new HashMap<>();
            for (ConnectionSnapshot snapshot : reader.readAll()) {
                current.put(snapshot.name(), snapshot);
            }
            for (DBPDataSourceContainer container : reader.dataSources()) {
                if (!isTarget(container.getName())) {
                    continue;
                }
                // Re-check the live definition: the connection may have been changed while this
                // dialog was open, and an integrated-authentication login must stay untouched.
                ConnectionSnapshot live = current.get(container.getName());
                if (live == null || !live.hasStoredPassword()) {
                    continue;
                }
                repository.changePassword(container, new String(secret));
                updated++;
            }
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.errorTitle, e.getMessage());
            return;
        } finally {
            SecretBox.wipe(secret);
        }
        super.okPressed();
    }

    private boolean isTarget(String connectionName) {
        for (ConnectionSnapshot target : targets) {
            if (target.name().equals(connectionName)) {
                return true;
            }
        }
        return false;
    }
}
