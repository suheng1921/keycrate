/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.internal.util.codec.FormatRegistry;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

/**
 * Asks which format, which connections, the target file and whether plain text passwords are
 * included.
 * <p>
 * The clipboard is offered as a format of its own (CSV text or JSON text) instead of a separate
 * check box, so the dialog always knows whether it will write a file or the clipboard.
 * </p>
 */
public final class ExportDialog extends Dialog {

    /** One entry of the format combo box: a file format, or its clipboard text variant. */
    public record ExportChoice(ConnectionFormat format, boolean clipboard) {}

    private static String lastDirectory;

    private final List<ConnectionFormat> formats = FormatRegistry.withDefaults().all();
    private final List<ExportChoice> choices = new ArrayList<>();
    private final int selectedCount;
    private final int totalCount;

    private Combo formatCombo;
    private Text targetText;
    private Button browseButton;
    private Button includePasswords;
    private Button scopeSelected;
    private Button scopeAll;
    private boolean targetTouched;
    private ExportChoice resultChoice;
    private String resultTarget;
    private boolean resultIncludePasswords;
    private boolean resultSelectedOnly;

    public ExportDialog(Shell parent, int selectedCount, int totalCount) {
        super(parent);
        // Modal to the KeyCrate window only; the workbench keeps working.
        setShellStyle((getShellStyle() & ~SWT.APPLICATION_MODAL) | SWT.PRIMARY_MODAL);
        this.selectedCount = selectedCount;
        this.totalCount = totalCount;
        for (ConnectionFormat format : formats) {
            choices.add(new ExportChoice(format, false));
            if (!format.isEncrypted()) {
                choices.add(new ExportChoice(format, true));
            }
        }
    }

    /** The selected entry: a file format or a clipboard variant of one. */
    public ExportChoice getChoice() {
        if (resultChoice != null) {
            return resultChoice;
        }
        if (formatCombo == null || formatCombo.isDisposed()) {
            return choices.get(0);
        }
        int index = formatCombo.getSelectionIndex();
        return index < 0 ? choices.get(0) : choices.get(index);
    }

    public ConnectionFormat getFormat() {
        return getChoice().format();
    }

    public boolean isClipboard() {
        return getChoice().clipboard();
    }

    /** The chosen target file, or {@code null} when nothing was typed and the clipboard is used. */
    public String getTargetPath() {
        if (resultChoice != null) {
            return resultTarget;
        }
        String text = targetText == null ? "" : targetText.getText().trim();
        return text.isEmpty() ? null : text;
    }

    public boolean isIncludePasswords() {
        if (resultChoice != null) {
            return resultIncludePasswords;
        }
        return includePasswords.getSelection();
    }

    public boolean isSelectedOnly() {
        if (resultChoice != null) {
            return resultSelectedOnly;
        }
        return scopeSelected.getSelection() && selectedCount > 0;
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(Messages.exportTitle);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(3, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Label formatLabel = new Label(body, SWT.NONE);
        formatLabel.setText(Messages.exportFormat);
        formatCombo = new Combo(body, SWT.READ_ONLY | SWT.DROP_DOWN);
        for (ExportChoice choice : choices) {
            formatCombo.add(labelOf(choice));
        }
        formatCombo.select(0);
        formatCombo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        formatCombo.addListener(SWT.Selection, event -> updateForFormat());

        Label targetLabel = new Label(body, SWT.NONE);
        targetLabel.setText(Messages.exportTarget);
        targetText = new Text(body, SWT.SINGLE | SWT.BORDER);
        targetText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        targetText.addListener(SWT.Modify, event -> targetTouched = true);
        browseButton = new Button(body, SWT.PUSH);
        browseButton.setText(Messages.exportChooseFile);
        browseButton.addListener(SWT.Selection, event -> chooseTarget());

        scopeSelected = new Button(body, SWT.RADIO);
        scopeSelected.setText(Messages.format(Messages.exportSelected, selectedCount));
        scopeSelected.setEnabled(selectedCount > 0);
        scopeSelected.setSelection(selectedCount > 0);
        scopeSelected.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

        scopeAll = new Button(body, SWT.RADIO);
        scopeAll.setText(Messages.format(Messages.exportAll, totalCount));
        scopeAll.setSelection(selectedCount == 0);
        scopeAll.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

        includePasswords = new Button(body, SWT.CHECK);
        includePasswords.setText(Messages.exportIncludePasswords);
        includePasswords.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

        updateForFormat();
        return area;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.OK_ID, Messages.buttonOk, true);
        createButton(parent, IDialogConstants.CANCEL_ID, Messages.buttonCancel, false);
    }

    @Override
    protected void okPressed() {
        ExportChoice choice = getChoice();
        if (!choice.clipboard()) {
            String target = getTargetPath();
            if (target == null) {
                MessageDialog.openError(getShell(), Messages.errorTitle, Messages.errorNoTarget);
                targetText.setFocus();
                return;
            }
            Path path;
            try {
                path = Path.of(target).toAbsolutePath();
            } catch (InvalidPathException e) {
                MessageDialog.openError(getShell(), Messages.errorTitle, Messages.errorNoTarget);
                return;
            }
            Path folder = path.getParent();
            if (Files.isDirectory(path) || folder == null || !Files.isDirectory(folder)) {
                MessageDialog.openError(getShell(), Messages.errorTitle, Messages.errorNoTarget);
                return;
            }
            if (Files.exists(path) && !MessageDialog.openConfirm(getShell(), Messages.exportOverwriteTitle,
                    Messages.format(Messages.exportOverwriteMessage, path.toString()))) {
                return;
            }
        }
        // Capture the answers before the shell is disposed: callers read them after open() returns.
        String answerTarget = choice.clipboard() ? null : getTargetPath();
        boolean answerIncludePasswords = includePasswords.getSelection();
        boolean answerSelectedOnly = scopeSelected.getSelection() && selectedCount > 0;
        resultChoice = choice;
        resultTarget = answerTarget;
        resultIncludePasswords = answerIncludePasswords;
        resultSelectedOnly = answerSelectedOnly;
        super.okPressed();
    }

    /** Suggested file name for a format, shared with the dialog so both stay in sync. */
    public static String suggestFileName(ConnectionFormat format) {
        return "keycrate-export." + format.fileExtension();
    }

    private String labelOf(ExportChoice choice) {
        if (!choice.clipboard()) {
            return choice.format().displayName();
        }
        String key = "json".equalsIgnoreCase(choice.format().id()) ? Messages.exportClipboardJson : Messages.exportClipboardCsv;
        return Messages.format(key, choice.format().displayName());
    }

    private void updateForFormat() {
        ExportChoice choice = getChoice();
        boolean toFile = !choice.clipboard();
        targetText.setEnabled(toFile);
        browseButton.setEnabled(toFile);
        if (!toFile) {
            return;
        }
        if (!targetTouched || getTargetPath() == null) {
            targetTouched = false;
            targetText.setText(defaultTarget(choice.format()));
        }
    }

    private String defaultTarget(ConnectionFormat format) {
        String directory = lastDirectory;
        if (directory == null || directory.isEmpty()) {
            directory = System.getProperty("user.home", ".");
        }
        return Path.of(directory, suggestFileName(format)).toString();
    }

    private void chooseTarget() {
        ConnectionFormat format = getFormat();
        FileDialog fileDialog = new FileDialog(getShell(), SWT.SAVE);
        fileDialog.setFileName(suggestFileName(format));
        fileDialog.setFilterExtensions(new String[] {"*." + format.fileExtension()});
        fileDialog.setFilterNames(new String[] {format.displayName()});
        String current = getTargetPath();
        if (current != null) {
            try {
                Path path = Path.of(current);
                if (path.getParent() != null) {
                    fileDialog.setFilterPath(path.getParent().toString());
                }
                fileDialog.setFileName(path.getFileName().toString());
            } catch (InvalidPathException e) {
                // keep the suggestion
            }
        }
        String target = fileDialog.open();
        if (target == null) {
            return;
        }
        Path path = Path.of(target).toAbsolutePath();
        if (path.getParent() != null) {
            lastDirectory = path.getParent().toString();
        }
        targetTouched = true;
        targetText.setText(path.toString());
    }
}
