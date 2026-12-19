import { ChangeDetectionStrategy, Component } from "@angular/core";
import { AbstractControl, FormControl, FormGroup } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { Name } from "src/app/shared/components/shared/name";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, ViewContext, } from "src/app/shared/components/shared/oe-formly-component";
import { ChannelAddress, CurrentData, Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { extractErrorMessage } from "src/app/shared/utils/error/error.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { environment } from "src/environments";
import { EvcsChargeModeViewModel } from "../../shared/shared";

@Component({
    selector: "oe-evse-charge-mode",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: false,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [
        `
            ::ng-deep formly-form {
                height: 100% !important;
            }
        `,
    ],
})
export class ChargeModeComponent extends AbstractFormlyComponent<EvcsChargeModeViewModel> {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";
    private component: EdgeConfig.Component | null = null;
    private modeChannel: ChannelAddress | null = null;

    constructor(protected override service: Service) {
        super();
    }

    public static generateView(
        translate: TranslateService,
        component: EdgeConfig.Component | null,
        edge: Edge | null,
    ): OeFormlyView<EvcsChargeModeViewModel> {
        AssertionUtils.assertIsDefined(component);
        AssertionUtils.assertIsDefined(edge);

        const chargePoint: EdgeConfig.Component | null =
            edge.getCurrentConfig()?.getComponentFromOtherComponentsProperty(component.id, "chargePoint.id") ?? null;
        const isKebaP40Component: boolean = chargePoint?.factoryId === "Evse.ChargePoint.Keba.Modbus";
        const cluster = ChargeModeComponent.getPriorityCluster(edge, component.id);

        const lines: OeFormlyField<EvcsChargeModeViewModel>[] = [
            {
                type: "info-line",
                name: translate.instant("EVSE_SINGLE.SETTINGS.CHARGE_MODE"),
                style: {
                    name: {
                        fontWeight: "bold",
                        textAlign: "center",
                        fontSize: "1rem",
                        paddingBottom: "calc(var(--ion-padding) * 4)",
                    },
                },
            },
            {
                type: "radio-buttons-from-form-control-line",
                name: "phase-switching",
                controlName: "mode", // propertyname
                buttons: [
                    {
                        name: translate.instant("EDGE.INDEX.WIDGETS.EVCS.ZERO"),
                        value: Mode.ZERO,
                    },
                    {
                        name: translate.instant("EDGE.INDEX.WIDGETS.EVCS.SURPLUS"),
                        value: Mode.SURPLUS,
                    },
                    {
                        name: translate.instant("EDGE.INDEX.WIDGETS.EVCS.MINIMUM"),
                        value: Mode.MINIMUM,
                    },
                    {
                        name: translate.instant("EDGE.INDEX.WIDGETS.EVCS.FORCE_CHARGE"),
                        value: Mode.FORCE,
                    },
                ],
            },
            {
                type: "info-line",
                html: translate.instant("EDGE.INDEX.WIDGETS.EVSE.KEBA_WARNING", {
                    edgeShortName: environment.edgeShortName,
                    edgeLongName: environment.edgeLongName,
                }),
                customClass: "ion-font-size-larger",
                hide: (el) =>
                    (el.mode !== Mode.SURPLUS && el.mode !== Mode.ZERO) || component == null || !isKebaP40Component,
            },
        ];
        if (cluster != null) {
            lines.push(
                {
                    type: "toggle-line",
                    name: translate.instant("EVSE_SINGLE.SETTINGS.STORAGE_PRIORITY"),
                    controlName: "surplusEssHasPriority",
                },
                {
                    type: "info-line",
                    name: translate.instant("EVSE_SINGLE.SETTINGS.STORAGE_PRIORITY_DESCRIPTION"),
                },
            );
            if ((cluster.component.getPropertyFromComponent<string[]>("ctrl.ids")?.length ?? 0) > 1) {
                lines.push({
                    type: "info-line",
                    name: translate.instant("EVSE_SINGLE.SETTINGS.STORAGE_PRIORITY_SHARED"),
                });
            }
        }
        return {
            title: Name.METER_ALIAS_OR_ID(component),
            lines: lines,
            component: component,
            edge: edge,
        };
    }

    private static getPriorityCluster(
        edge: Edge,
        singleId: string,
    ): { component: EdgeConfig.Component; priority: boolean } | null {
        if (!edge.roleIsAtLeast(Role.OWNER)) {
            return null;
        }
        const clusters =
            edge
                .getCurrentConfig()
                ?.getComponentsByFactory("Evse.Controller.Cluster")
                .filter((cluster) => {
                    const ids = cluster.getPropertyFromComponent<unknown>("ctrl.ids");
                    return (
                        cluster.isEnabled &&
                        Array.isArray(ids) &&
                        ids.every((id) => typeof id === "string") &&
                        ids.includes(singleId)
                    );
                }) ?? [];
        if (clusters.length !== 1) {
            return null;
        }
        const component = clusters[0];
        const priority = ChargeModeComponent.getPriorityValue(
            component.getPropertyFromComponent<unknown>("surplusEssHasPriority"),
        );
        if (priority === null) {
            return null;
        }
        return { component, priority };
    }

    private static getPriorityValue(value: unknown): boolean | null {
        if (typeof value === "boolean") {
            return value;
        }
        if (value === "true") {
            return true;
        }
        if (value === "false") {
            return false;
        }
        return null;
    }

    protected override onCurrentData(currentData: CurrentData): void {
        this.setFormControlSafelyWithChannel<number>(this.form(), "mode", currentData, this.modeChannel);
    }

    protected override generateView(viewContext: ViewContext): OeFormlyView<EvcsChargeModeViewModel> {
        this.component = this.getComponent();
        return ChargeModeComponent.generateView(viewContext.translate, this.component, viewContext.edge);
    }

    protected override getFormGroup(): FormGroup {
        this.component ??= this.getComponent();
        AssertionUtils.assertIsDefined(this.component);
        const form = new FormGroup<Record<string, AbstractControl<unknown>>>({
            mode: new FormControl(this.component.getPropertyFromComponent<Mode>("mode")),
        });
        const cluster = ChargeModeComponent.getPriorityCluster(this.getEdge(), this.component.id);
        if (cluster != null) {
            form.addControl("surplusEssHasPriority", new FormControl(cluster.priority));
        }
        // Config notifications from the first request must not discard the other pending change.
        for (const name of Object.keys(form.controls)) {
            const pending = FormUtils.findFormControlSafely(this.form(), name);
            if (pending?.dirty) {
                form.setControl(name, pending);
                form.markAsDirty();
            }
        }
        return form;
    }

    protected override async applyChanges(
        fg: FormGroup,
        service: Service,
        websocket: Websocket,
        component: EdgeConfig.Component | null,
        edge: Edge | null,
    ): Promise<void> {
        AssertionUtils.assertIsDefined(component);
        AssertionUtils.assertIsDefined(edge);
        const cluster = ChargeModeComponent.getPriorityCluster(edge, component.id)?.component ?? null;
        const changes = this.buildUpdateComponentArr(fg).flatMap(({ name, value }) => {
            const target = name === "mode" ? component : cluster;
            if (target == null || (name !== "mode" && name !== "surplusEssHasPriority")) {
                return [];
            }
            const isPriority = name === "surplusEssHasPriority";
            const currentValue = target.getPropertyFromComponent<unknown>(name);
            const normalizedValue = isPriority ? ChargeModeComponent.getPriorityValue(value) : value;
            const normalizedCurrentValue = isPriority
                ? ChargeModeComponent.getPriorityValue(currentValue)
                : currentValue;
            if (isPriority && normalizedValue === null) {
                return [];
            }
            if (normalizedValue === normalizedCurrentValue) {
                FormUtils.findFormControlSafely(fg, name)?.markAsPristine();
                return [];
            }
            return [{ name, value: normalizedValue }];
        });
        if (changes.length === 0) {
            fg.markAsPristine();
            return;
        }

        service.startSpinner("formly-field-modal");
        try {
            for (const property of changes) {
                const target: EdgeConfig.Component | null = property.name === "mode" ? component : cluster;
                AssertionUtils.assertIsDefined(target);
                await edge.updateComponentConfig(websocket, target.id, [property]);
                FormUtils.findFormControlSafely(fg, property.name)?.markAsPristine();
            }
            this.skipCurrentData = true;
            service.toast(this.translate.instant("GENERAL.CHANGE_ACCEPTED"), "success");
        } catch (reason) {
            service.toast(
                this.translate.instant("GENERAL.CHANGE_FAILED") + "\n" + extractErrorMessage(reason),
                "danger",
            );
        } finally {
            service.stopSpinner("formly-field-modal");
        }
    }

    protected override async getChannelAddresses(): Promise<ChannelAddress[]> {
        const component = this.getComponent();

        if (component?.id === undefined) {
            return [];
        }
        this.modeChannel = new ChannelAddress(component.id, "_PropertyMode");
        return [this.modeChannel];
    }
}

export enum Mode {
    ZERO = "ZERO", //
    MINIMUM = "MINIMUM", //
    SURPLUS = "SURPLUS", //
    FORCE = "FORCE", //
}
