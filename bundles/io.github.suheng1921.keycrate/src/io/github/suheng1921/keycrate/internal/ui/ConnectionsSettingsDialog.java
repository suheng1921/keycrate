/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.core.ConnectionExportService;
import io.github.suheng1921.keycrate.internal.core.ConnectionImportService;
import io.github.suheng1921.keycrate.internal.core.DBeaverCredentialReader;
import io.github.suheng1921.keycrate.internal.core.MasterPasswordService;
import io.github.suheng1921.keycrate.internal.util.SecretBox;
import io.github.suheng1921.keycrate.internal.util.codec.FormatRegistry;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.events.ShellAdapter;
import org.eclipse.swt.events.ShellEvent;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;

/**
 * The main KeyCrate window: every saved DBeaver connection with its URL, driver, user name and
 * password. Passwords stay masked until the user explicitly reveals them.
 */
public final class ConnectionsSettingsDialog extends Dialog {

    /** The window currently open, so a second invocation only raises it instead of stacking copies. */
    private static ConnectionsSettingsDialog current;

    private final FormatRegistry formats = FormatRegistry.withDefaults();
    private final DBeaverCredentialReader reader = new DBeaverCredentialReader();
    private final ConnectionExportService exporter = new ConnectionExportService(formats);
    private final ConnectionImportService importer = new ConnectionImportService();
    private final MasterPasswordService master = new MasterPasswordService();

    private TableViewer viewer;
    private Label status;
    private Button revealButton;
    private Font monoFont;
    private List<ConnectionSnapshot> connections = new ArrayList<>();
    private boolean revealed;

    /** Set once the master password was verified in this window; cleared when the window closes. */
    private boolean secretsVerified;
    /** Set once the plain-text warning was confirmed in this window. */
    private boolean revealWarningShown;

    public ConnectionsSettingsDialog(Shell parent) {
        super(parent);
        // JFace defaults a Dialog to SWT.APPLICATION_MODAL, which blocks the whole workbench. This
        // window is meant to sit next to DBeaver, so drop the modal bits entirely: plain
        // SHELL_TRIM has no APPLICATION_MODAL/PRIMARY_MODAL/SYSTEM_MODAL. The child dialogs
        // (export, import, batch, master password) are modal to this shell only.
        setShellStyle(SWT.SHELL_TRIM | SWT.RESIZE | SWT.MAX | SWT.MIN);
        setBlockOnOpen(false);
        current = this;
    }

    /**
     * Opens the settings window, or raises the one that is already open.
     *
     * @param parent shell of the workbench window that hosts the command
     */
    public static void openWindow(Shell parent) {
        if (current != null) {
            Shell existing = current.getShell();
            if (existing != null && !existing.isDisposed()) {
                existing.setMinimized(false);
                existing.forceActive();
                return;
            }
            current = null;
        }
        new ConnectionsSettingsDialog(parent).open();
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(Messages.dialogTitle);
        shell.setMinimumSize(720, 380);
        shell.addDisposeListener(event -> {
            if (current == ConnectionsSettingsDialog.this) {
                current = null;
            }
        });
        // The window lives longer than a modal dialog would, so keep the table in step with
        // DBeaver whenever the user comes back to it - unless plain text is currently on screen.
        shell.addShellListener(new ShellAdapter() {
            @Override
            public void shellActivated(ShellEvent event) {
                if (!revealed && viewer != null && !viewer.getTable().isDisposed()) {
                    reload();
                }
            }
        });
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(2, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Composite tableArea = new Composite(body, SWT.NONE);
        tableArea.setLayout(new GridLayout(1, false));
        GridData tableAreaData = new GridData(SWT.FILL, SWT.FILL, true, true);
        tableAreaData.widthHint = 1000;
        tableAreaData.heightHint = 340;
        tableArea.setLayoutData(tableAreaData);

        viewer = new TableViewer(tableArea, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);
        Table table = viewer.getTable();
        table.setHeaderVisible(true);
        table.setLinesVisible(true);
        table.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
        viewer.setContentProvider(ArrayContentProvider.getInstance());
        createColumns(table);

        status = new Label(tableArea, SWT.NONE);
        status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Composite actions = new Composite(tableArea, SWT.NONE);
        actions.setLayout(new GridLayout(5, true));
        actions.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        revealButton = new Button(actions, SWT.PUSH);
        revealButton.setText(Messages.buttonReveal);
        revealButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        revealButton.addListener(SWT.Selection, event -> toggleReveal());

        Button copy = new Button(actions, SWT.PUSH);
        copy.setText(Messages.buttonCopy);
        copy.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        copy.addListener(SWT.Selection, event -> copyPassword());

        Button refresh = new Button(actions, SWT.PUSH);
        refresh.setText(Messages.buttonRefresh);
        refresh.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        refresh.addListener(SWT.Selection, event -> reload());

        Button export = new Button(actions, SWT.PUSH);
        export.setText(Messages.buttonExport);
        export.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        export.addListener(SWT.Selection, event -> exportConnections());

        Button importButton = new Button(actions, SWT.PUSH);
        importButton.setText(Messages.buttonImport);
        importButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        importButton.addListener(SWT.Selection, event -> importConnections());

        Composite extra = new Composite(tableArea, SWT.NONE);
        extra.setLayout(new GridLayout(2, true));
        extra.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Button batch = new Button(extra, SWT.PUSH);
        batch.setText(Messages.buttonBatchPassword);
        batch.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        batch.addListener(SWT.Selection, event -> batchChangePassword());

        Button masterButton = new Button(extra, SWT.PUSH);
        masterButton.setText(Messages.buttonMasterPassword);
        masterButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        masterButton.addListener(SWT.Selection, event -> manageMasterPassword());

        reload();
        return area;
    }

    private void createColumns(Table table) {
        monoFont = createMonoFont();

        addColumn(table, Messages.columnName, 220, snapshot -> snapshot.name());
        addColumn(table, Messages.columnDriver, 120, snapshot -> snapshot.driverName().isEmpty()
                ? snapshot.provider() : snapshot.driverName());
        addColumn(table, Messages.columnUrl, 380, snapshot -> snapshot.url());
        addColumn(table, Messages.columnUser, 130, snapshot -> snapshot.userName());
        TableViewerColumn passwordColumn = addColumn(table, Messages.columnPassword, 150, this::passwordCell);
        passwordColumn.getColumn().setAlignment(SWT.LEFT);
    }

    private TableViewerColumn addColumn(Table table, String title, int width,
                                        java.util.function.Function<ConnectionSnapshot, String> text) {
        TableColumn column = new TableColumn(table, SWT.LEFT);
        column.setText(title);
        column.setWidth(width);
        TableViewerColumn viewerColumn = new TableViewerColumn(viewer, column);
        viewerColumn.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                return element instanceof ConnectionSnapshot snapshot ? text.apply(snapshot) : "";
            }

            @Override
            public Font getFont(Object element) {
                return monoFont;
            }
        });
        return viewerColumn;
    }

    private Font createMonoFont() {
        Font base = viewer.getTable().getFont();
        FontData[] data = base.getFontData();
        for (FontData entry : data) {
            entry.setName("Consolas");
        }
        return new Font(base.getDevice(), data);
    }

    private String passwordCell(ConnectionSnapshot snapshot) {
        if (snapshot.password().isEmpty()) {
            return snapshot.savePassword() ? Messages.passwordIntegrated : Messages.passwordNotSaved;
        }
        return revealed ? snapshot.password() : Messages.passwordMask;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.OK_ID, Messages.buttonClose, true);
    }

    @Override
    protected void cancelPressed() {
        setReturnCode(IDialogConstants.CANCEL_ID);
        close();
    }

    @Override
    public boolean close() {
        secretsVerified = false;
        revealWarningShown = false;
        if (monoFont != null) {
            monoFont.dispose();
            monoFont = null;
        }
        return super.close();
    }

    // ------------------------------------------------------------------ data

    private void reload() {
        Job job = new Job("Load DBeaver connections") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                try {
                    List<ConnectionSnapshot> loaded = reader.readAll();
                    getShell().getDisplay().asyncExec(() -> applyLoaded(loaded));
                } catch (CredentialException e) {
                    getShell().getDisplay().asyncExec(() -> showError(Messages.errorRead + " " + e.getMessage()));
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(false);
        job.schedule();
    }

    private void applyLoaded(List<ConnectionSnapshot> loaded) {
        if (viewer == null || viewer.getTable().isDisposed()) {
            return;
        }
        connections = loaded;
        viewer.setInput(loaded.toArray());
        viewer.refresh();
        status.setText(Messages.format(Messages.dialogStatus, loaded.size()));
    }

    private List<ConnectionSnapshot> selected() {
        IStructuredSelection selection = viewer.getStructuredSelection();
        List<ConnectionSnapshot> result = new ArrayList<>();
        for (Object element : selection.toList()) {
            if (element instanceof ConnectionSnapshot snapshot) {
                result.add(snapshot);
            }
        }
        return result;
    }

    // --------------------------------------------------------------- actions

    private void toggleReveal() {
        if (!revealed) {
            if (!ensureSecretsAllowed()) {
                return;
            }
            if (!revealWarningShown) {
                revealWarningShown = true;
                if (!MessageDialog.openConfirm(getShell(), Messages.revealConfirmTitle, Messages.revealConfirmMessage)) {
                    return;
                }
            }
        }
        revealed = !revealed;
        revealButton.setText(revealed ? Messages.buttonHide : Messages.buttonReveal);
        viewer.refresh();
    }

    private void copyPassword() {
        List<ConnectionSnapshot> selection = selected();
        if (selection.isEmpty()) {
            MessageDialog.openInformation(getShell(), Messages.errorTitle, Messages.errorNoSelection);
            return;
        }
        ConnectionSnapshot snapshot = selection.get(0);
        if (snapshot.password().isEmpty()) {
            MessageDialog.openInformation(getShell(), Messages.errorTitle, Messages.passwordNotSaved);
            return;
        }
        if (!ensureSecretsAllowed()) {
            return;
        }
        Clipboard clipboard = new Clipboard(getShell().getDisplay());
        try {
            clipboard.setContents(new Object[] {snapshot.password()}, new Transfer[] {TextTransfer.getInstance()});
        } catch (RuntimeException e) {
            MessageDialog.openError(getShell(), Messages.errorTitle, Messages.format(Messages.errorCopy, e.getMessage()));
        } finally {
            clipboard.dispose();
        }
    }

    private void exportConnections() {
        List<ConnectionSnapshot> selection = selected();
        ExportDialog dialog = new ExportDialog(getShell(), selection.isEmpty() ? 0 : selection.size(), connections.size());
        if (dialog.open() != IDialogConstants.OK_ID) {
            return;
        }
        List<ConnectionSnapshot> source = dialog.isSelectedOnly() && !selection.isEmpty() ? selection : connections;
        ExportDialog.ExportChoice choice = dialog.getChoice();
        ConnectionFormat format = choice.format();
        boolean withPasswords = dialog.isIncludePasswords();
        char[] passphrase = null;
        try {
            if (withPasswords && !ensureSecretsAllowed()) {
                return;
            }
            if (format.isEncrypted()) {
                passphrase = PassphraseDialog.ask(getShell(), Messages.passphraseTitle,
                        Messages.passphraseMessage + " (" + format.displayName() + ")", true);
                if (passphrase == null) {
                    return;
                }
            }
            FormatOptions options = withPasswords ? FormatOptions.withSecrets(passphrase) : new FormatOptions(false, passphrase);
            if (choice.clipboard()) {
                String text = exporter.renderText(format.id(), source, options);
                Clipboard clipboard = new Clipboard(getShell().getDisplay());
                try {
                    clipboard.setContents(new Object[] {text}, new Transfer[] {TextTransfer.getInstance()});
                } finally {
                    clipboard.dispose();
                }
                MessageDialog.openInformation(getShell(), Messages.exportTitle,
                        Messages.format(Messages.exportClipboard, source.size()));
                return;
            }
            String target = dialog.getTargetPath();
            if (target == null) {
                FileDialog fileDialog = new FileDialog(getShell(), SWT.SAVE);
                fileDialog.setFileName(ExportDialog.suggestFileName(format));
                fileDialog.setFilterExtensions(new String[] {"*." + format.fileExtension()});
                target = fileDialog.open();
            }
            if (target == null) {
                return;
            }
            Path path = Path.of(target).toAbsolutePath();
            exporter.write(path, format.id(), source, options);
            if (MessageDialog.openQuestion(getShell(), Messages.exportTitle,
                    Messages.format(Messages.exportDoneAskOpen, source.size(), path.toString()))) {
                openInFileManager(path);
            } else {
                MessageDialog.openInformation(getShell(), Messages.exportTitle,
                        Messages.format(Messages.exportDone, source.size(), path.toString()));
            }
        } catch (CredentialException | InvalidPathException e) {
            showError(Messages.format(Messages.errorExport, e.getMessage()));
        } finally {
            SecretBox.wipe(passphrase);
        }
    }

    /** Reveals the exported file in the platform file manager, falling back to its folder. */
    private void openInFileManager(Path target) {
        Path absolute = target.toAbsolutePath();
        if (File.separatorChar == '\\') {
            try {
                new ProcessBuilder("explorer.exe", "/select," + absolute).start();
                return;
            } catch (IOException | RuntimeException e) {
                // fall through to the folder fallback
            }
        }
        Path folder = absolute.getParent();
        if (folder != null && Program.launch(folder.toString())) {
            return;
        }
        MessageDialog.openWarning(getShell(), Messages.exportTitle,
                Messages.format(Messages.errorOpenFolder, absolute.toString()));
    }

    private void importConnections() {
        if (!ensureSecretsAllowed()) {
            return;
        }
        FileDialog fileDialog = new FileDialog(getShell(), SWT.OPEN);
        fileDialog.setFilterExtensions(new String[] {"*.csv", "*.json", "*.dbcm", "*.*"});
        String target = fileDialog.open();
        if (target == null) {
            return;
        }
        Path path = Path.of(target);
        ConnectionFormat format = formats.byExtension(extensionOf(path));
        if (format == null) {
            showError(Messages.format(Messages.errorImport, "unsupported file: " + path.getFileName()));
            return;
        }
        char[] passphrase = null;
        try {
            if (format.isEncrypted()) {
                passphrase = PassphraseDialog.ask(getShell(), Messages.passphraseTitle, Messages.passphraseMessage, false);
                if (passphrase == null) {
                    return;
                }
            }
            FormatOptions options = new FormatOptions(true, passphrase);
            List<ConnectionSnapshot> parsed = format.read(Files.readAllBytes(path), options);
            if (parsed.isEmpty()) {
                MessageDialog.openInformation(getShell(), Messages.importTitle, Messages.importNoRows);
                return;
            }
            ImportDialog dialog = new ImportDialog(getShell(), importer, parsed);
            if (dialog.open() != IDialogConstants.OK_ID) {
                return;
            }
            ConnectionImportService.Result result = dialog.result();
            if (result != null) {
                MessageDialog.openInformation(getShell(), Messages.importTitle,
                        Messages.format(Messages.importResult, result.created(), result.updated(), result.skipped()));
                reload();
            }
        } catch (CredentialException | java.io.IOException e) {
            showError(Messages.format(Messages.errorImport, e.getMessage()));
        } finally {
            SecretBox.wipe(passphrase);
        }
    }

    private void batchChangePassword() {
        List<ConnectionSnapshot> selection = selected();
        // Only connections that really hold a password today. Integrated authentication, the
        // bundled sample and every other password-less login stay untouched.
        List<ConnectionSnapshot> targets = BatchPasswordDialog.eligibleForBatch(
                selection.isEmpty() ? connections : selection);
        if (targets.isEmpty()) {
            MessageDialog.openInformation(getShell(), Messages.batchTitle, Messages.batchNoEligible);
            return;
        }
        if (!ensureSecretsAllowed()) {
            return;
        }
        BatchPasswordDialog dialog = new BatchPasswordDialog(getShell(), targets);
        if (dialog.open() == IDialogConstants.OK_ID) {
            MessageDialog.openInformation(getShell(), Messages.batchTitle,
                    Messages.format(Messages.batchDone, dialog.updatedCount()));
        }
    }

    private void manageMasterPassword() {
        new MasterPasswordDialog(getShell(), master, () -> secretsVerified = false).open();
    }

    // --------------------------------------------------------------- helpers

    private boolean ensureSecretsAllowed() {
        if (!master.isEnabled()) {
            return true;
        }
        if (secretsVerified) {
            return true;
        }
        char[] passphrase = PassphraseDialog.ask(getShell(), Messages.masterVerifyTitle, Messages.masterVerifyMessage, false);
        if (passphrase == null) {
            return false;
        }
        try {
            master.verify(passphrase);
            secretsVerified = true;
            return true;
        } catch (CredentialException e) {
            showError(Messages.masterWrongPassphrase);
            return false;
        } finally {
            SecretBox.wipe(passphrase);
        }
    }

    private void showError(String message) {
        MessageDialog.openError(getShell(), Messages.errorTitle, message);
    }

    private static String extensionOf(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
}
