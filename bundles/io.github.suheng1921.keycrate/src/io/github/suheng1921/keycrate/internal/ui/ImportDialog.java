/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.ui;

import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.internal.core.ConnectionImportService;
import io.github.suheng1921.keycrate.internal.core.ConnectionImportService.Action;
import io.github.suheng1921.keycrate.internal.core.ConnectionImportService.Plan;
import io.github.suheng1921.keycrate.internal.core.ConnectionImportService.Strategy;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;

/** Shows what an import will do and applies it on OK. */
public final class ImportDialog extends Dialog {

    private final ConnectionImportService importer;
    private final List<ConnectionSnapshot> parsed;

    private Combo strategyCombo;
    private TableViewer viewer;
    private Label summary;
    private List<Plan> plans = new ArrayList<>();
    private ConnectionImportService.Result result;

    public ImportDialog(Shell parent, ConnectionImportService importer, List<ConnectionSnapshot> parsed) {
        super(parent);
        // Modal to the KeyCrate window only; the workbench keeps working.
        setShellStyle((getShellStyle() & ~SWT.APPLICATION_MODAL) | SWT.PRIMARY_MODAL | SWT.RESIZE | SWT.MAX);
        this.importer = importer;
        this.parsed = parsed;
    }

    /** Result of the applied import, {@code null} when the dialog was cancelled. */
    public ConnectionImportService.Result result() {
        return result;
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText(Messages.importTitle);
        shell.setMinimumSize(760, 420);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(2, false));
        body.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Label strategyLabel = new Label(body, SWT.NONE);
        strategyLabel.setText(Messages.importStrategy);
        strategyCombo = new Combo(body, SWT.READ_ONLY | SWT.DROP_DOWN);
        for (Strategy strategy : Strategy.values()) {
            strategyCombo.add(strategy.label());
        }
        strategyCombo.select(0);
        strategyCombo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        strategyCombo.addListener(SWT.Selection, event -> refreshPlans());

        viewer = new TableViewer(body, SWT.BORDER | SWT.FULL_SELECTION | SWT.V_SCROLL);
        Table table = viewer.getTable();
        table.setHeaderVisible(true);
        table.setLinesVisible(true);
        table.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
        viewer.setContentProvider(ArrayContentProvider.getInstance());

        addColumn(table, Messages.importAction, 90, plan -> actionLabel(plan.action()));
        addColumn(table, Messages.columnName, 200, plan -> plan.item().name());
        addColumn(table, Messages.columnDriver, 120, plan -> plan.item().driverName().isEmpty()
                ? plan.item().driverId() : plan.item().driverName());
        addColumn(table, Messages.columnUrl, 300, plan -> plan.item().url());
        addColumn(table, Messages.columnUser, 120, plan -> plan.item().userName());
        addColumn(table, Messages.importReason, 200, Plan::reason);

        summary = new Label(body, SWT.NONE);
        summary.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        summary.setText(Messages.format(Messages.importPreview, parsed.size()));

        refreshPlans();
        return area;
    }

    private void addColumn(Table table, String title, int width,
                           java.util.function.Function<Plan, String> text) {
        TableColumn column = new TableColumn(table, SWT.LEFT);
        column.setText(title);
        column.setWidth(width);
        TableViewerColumn viewerColumn = new TableViewerColumn(viewer, column);
        viewerColumn.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                return element instanceof Plan plan ? text.apply(plan) : "";
            }
        });
    }

    private static String actionLabel(Action action) {
        return switch (action) {
            case CREATE -> Messages.importCreate;
            case UPDATE -> Messages.importUpdate;
            case SKIP -> Messages.importSkip;
        };
    }

    private Strategy strategy() {
        int index = strategyCombo.getSelectionIndex();
        Strategy[] values = Strategy.values();
        return index < 0 ? values[0] : values[index];
    }

    private void refreshPlans() {
        try {
            plans = importer.plan(parsed, strategy());
            viewer.setInput(plans.toArray());
            viewer.refresh();
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.errorTitle,
                    Messages.format(Messages.errorImport, e.getMessage()));
        }
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.OK_ID, Messages.buttonOk, true);
        createButton(parent, IDialogConstants.CANCEL_ID, Messages.buttonCancel, false);
    }

    @Override
    protected void okPressed() {
        try {
            result = importer.apply(plans);
        } catch (CredentialException e) {
            MessageDialog.openError(getShell(), Messages.errorTitle,
                    Messages.format(Messages.errorImport, e.getMessage()));
            return;
        }
        super.okPressed();
    }
}
