import { ChangeDetectionStrategy, Component, inject } from "@angular/core";
import { AbstractControl, FormControl, FormGroup, FormsModule, ReactiveFormsModule } from "@angular/forms";
import { AlertController } from "@ionic/angular";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { format } from "date-fns";
import { takeUntil } from "rxjs";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { MetaComponent } from "src/app/shared/components/edge/config-components/meta/meta";
import { ModalComponentsModule } from "src/app/shared/components/modal/modal.module";
import { Converter } from "src/app/shared/components/shared/converter";
import { Name } from "src/app/shared/components/shared/name";
import { AbstractFormlyComponent, OeFormlyAdvancedFields, OeFormlyField, OeFormlyView, ViewContext, } from "src/app/shared/components/shared/oe-formly-component";
import { PipeComponentsModule } from "src/app/shared/pipe/pipe.module";
import { LiveDataServiceProvider } from "src/app/shared/provider/live-data-service-provider";
import { LocaleProvider } from "src/app/shared/provider/locale-provider";
import { ChannelAddress, CurrentData, Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { Language } from "src/app/shared/type/language";
import { Role } from "src/app/shared/type/role";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { DateUtils } from "src/app/shared/utils/date/dateutils";
import { DateTimeFormats, DateTimeUtils } from "src/app/shared/utils/datetime/datetime-utils";
import { extractErrorMessage } from "src/app/shared/utils/error/error.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { NumberUtils } from "src/app/shared/utils/number/number-utils";
import { SohCycleSectionComponent } from "../../soh/components/soh-cycle-section/soh-cycle-section";
import { SohDeterminationService } from "../../soh/service/soh-determination.service";
import { SharedEssModes } from "../shared/ess-mode";
import cz from "../shared/i18n/cz.json";
import de from "../shared/i18n/de.json";
import en from "../shared/i18n/en.json";
import es from "../shared/i18n/es.json";
import fr from "../shared/i18n/fr.json";
import ja from "../shared/i18n/ja.json";
import lt from "../shared/i18n/lt.json";
import nl from "../shared/i18n/nl.json";
import sv from "../shared/i18n/sv.json";
import { SharedStorage } from "../shared/shared";

@Component({
    selector: "oe-common-storage-owner-guest-installer-details",
    standalone: true,
    templateUrl: "../../../../../shared/components/formly/formly-field-modal/template.html",

    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [
        CommonUiModule,
        ReactiveFormsModule,
        FormsModule,
        FormlyModule,
        PipeComponentsModule,
        ComponentsBaseModule,
        ModalComponentsModule,
        LocaleProvider,
        LiveDataServiceProvider,
    ],
})
export class CommonStorageSettingsComponent extends AbstractFormlyComponent<any> {
    private static CHANNEL_ID_EMERGENCY_RESERVE_SOC = "_PropertyReserveSoc";
    private static CHANNEL_ID_EMERGENCY_RESERVE_ENABLED = "_PropertyIsReserveSocEnabled";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_IS_RUNNING = "_PropertyIsRunning";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_SPECIFIED = "_PropertyTargetTimeSpecified";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME = "_PropertyTargetTime";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_SOC = "_PropertyTargetSoc";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_BUFFER = "_PropertyTargetTimeBuffer";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TERMINATION_BUFFER = "_PropertyTerminationBuffer";
    private static CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_EXPECTED_EPOCH_SECONDS = "ExpectedStartEpochSeconds";
    private static CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED = "IsEssChargeFromGridAllowed";
    private static readonly FACTORY_ID_SOH_CYCLE = "Controller.Ess.SoH.Cycle";
    private static readonly CHANNEL_IDS_SOH_CYCLE = [
        "_PropertyEnabled",
        "_PropertyIsRunning",
        "_PropertyLogVerbosity",
        "StateMachine",
        "SohPercent",
        "MeasuredCapacity",
        "IsBatteryBalanced",
        "IsMeasured",
    ] as const;
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";
    private readonly alertCtrl = inject(AlertController);
    private readonly sohDeterminationService = inject(SohDeterminationService);
    private readonly sohFormGroup = new FormGroup({});
    private readonly translationsReady: Promise<void>;

    constructor() {
        super();
        this.translationsReady = Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de,
            en,
            es,
            fr,
            ja,
            lt,
            nl,
            sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                this.translate.setTranslation(lang, translation, shouldMerge);
            }
        });
    }

    private static CONTROL_NAME_PREFIX = (component: EdgeConfig.Component) => component.id + "-";
    private static FORMCONTROL_GRID_SELL_OPTIMIZATION = (singleController: EdgeConfig.Component): string =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(singleController) + "gridSellOptimization";
    private static FORMCONTROL_GRID_OPTIMIZED_CHARGE = (singleController: EdgeConfig.Component): string =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(singleController) + "gridOptimizedCharge";
    private static FORMCONTROL_GRID_BUY_OPTIMIZATION = (singleController: EdgeConfig.Component): string =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(singleController) + "gridBuyOptimization";
    private static FORMCONTROL_CHARGE_FROM_GRID_ENABLED = (singleController: EdgeConfig.Component): string =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(singleController) + "chargeFromGridEnabled";
    private static FORMCONTROL_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED: (essComponent: EdgeConfig.Component) => string = (
        essComponent,
    ) => CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "isEssChargeFromGridAllowed";
    private static FORMCONTROL_EMERGENCY_RESERVE_ENABLED: (essComponent: EdgeConfig.Component) => string = (
        essComponent,
    ) => CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "emergencyReserveIsEnabled";
    private static FORMCONTROL_EMERGENCY_RESERVE_SOC: (essComponent: EdgeConfig.Component) => string = (essComponent) =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "emergencyReserveSoc";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING: (essComponent: EdgeConfig.Component) => string = (
        essComponent,
    ) => CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionIsRunning";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED: (
        essComponent: EdgeConfig.Component,
    ) => string = (essComponent) =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionTargetTimeSpecified";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME: (essComponent: EdgeConfig.Component) => string = (
        essComponent,
    ) => CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionTargetTime";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC: (essComponent: EdgeConfig.Component) => string = (
        essComponent,
    ) => CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionTargetSoc";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_BUFFER: (
        essComponent: EdgeConfig.Component,
    ) => string = (essComponent) =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionTargetTimeBuffer";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_TERMINATION_BUFFER: (
        essComponent: EdgeConfig.Component,
    ) => string = (essComponent) =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) + "prepareBatteryExtensionTerminationBuffer";
    private static FORMCONTROL_PREPARE_BATTERY_EXTENSION_EXPECTED_EPOCH_SECONDS: (
        essComponent: EdgeConfig.Component,
    ) => string = (essComponent) =>
        CommonStorageSettingsComponent.CONTROL_NAME_PREFIX(essComponent) +
        "prepareBatteryExtensionExpectedStartEpochSeconds";

    private static getMetaIsChargeFromGridAllowedFields(
        essComponent: EdgeConfig.Component,
        translate: TranslateService,
        navigateToGridSettings: () => void,
    ): OeFormlyField[] {
        const reserveEnabledControl =
            CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent);
        const isEssChargeFromGridAllowed =
            CommonStorageSettingsComponent.FORMCONTROL_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED(essComponent);
        const hideWhenReserveDisabled: NonNullable<OeFormlyField["hide"]> = (field) =>
            field[reserveEnabledControl] == 0;

        return [
            {
                type: "card-line",
                text: translate.instant("EDGE.INDEX.WIDGETS.STORAGE.GRID_CHARGE_ALLOWED_INFO"),
                icon: { name: "oe-info", size: "large", color: "primary" },
                link: {
                    text: translate.instant("EDGE.INDEX.GRID.SETTINGS_LINK"),
                    callback: navigateToGridSettings,
                },
                hide: (field) =>
                    hideWhenReserveDisabled(field) ||
                    NumberUtils.numberToBooleanOrElse(field[isEssChargeFromGridAllowed], false) !== true,
            },
            {
                type: "card-line",
                text: translate.instant("EDGE.INDEX.WIDGETS.STORAGE.GRID_CHARGE_NOT_ALLOWED_INFO"),
                icon: { name: "oe-info", size: "large", color: "primary" },
                link: {
                    text: translate.instant("EDGE.INDEX.GRID.SETTINGS_LINK"),
                    callback: navigateToGridSettings,
                },
                hide: (field) =>
                    hideWhenReserveDisabled(field) ||
                    NumberUtils.numberToBooleanOrElse(field[isEssChargeFromGridAllowed], true) !== false,
            },
        ];
    }

    private static getUpdateComponentPropertyEntry<T = string>(
        name: string,
        value: AbstractControl<T> | null,
    ): Parameters<Edge["updateComponentConfig"]>[2][number] | null {
        if (value == null) {
            return null;
        }
        return { name, value: value.value };
    }

    private static findEnabledSohCycleController(
        config: EdgeConfig,
        essComponent: EdgeConfig.Component,
    ): EdgeConfig.Component | null {
        return (
            config
                .getComponentsByFactory(CommonStorageSettingsComponent.FACTORY_ID_SOH_CYCLE)
                .find(
                    (component) =>
                        (component.isEnabled === true || component.hasPropertyValue("enabled", true) === true) &&
                        component.getPropertyFromComponent("ess.id") == essComponent.id,
                ) ?? null
        );
    }

    private static findEnabledControllerForSingleEss(
        config: EdgeConfig,
        factoryId: string,
        singleController: EdgeConfig.Component,
    ): EdgeConfig.Component | null {
        const essId = singleController.getPropertyFromComponent<string>("ess.id") ?? "ess0";
        return (
            config
                .getComponentsByFactory(factoryId)
                .find(
                    (component) =>
                        (component.isEnabled === true || component.hasPropertyValue("enabled", true) === true) &&
                        (component.getPropertyFromComponent<string>("ess.id") ?? "ess0") === essId,
                ) ?? null
        );
    }

    public override getFormGroup(): FormGroup {
        const edge = this.service.currentEdge();
        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);
        const essComponents = SharedStorage.getEssComponents(config);
        const formGroup: FormGroup = new FormGroup({});
        for (const essComponent of essComponents) {
            const prepareBatteryExtensionCtrl = config
                .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (prepareBatteryExtensionCtrl != null) {
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(essComponent),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC(essComponent),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(essComponent),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_BUFFER(
                        essComponent,
                    ),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TERMINATION_BUFFER(
                        essComponent,
                    ),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                        essComponent,
                    ),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_EXPECTED_EPOCH_SECONDS(
                        essComponent,
                    ),
                    new FormControl(null),
                );
            }
            const emergencyReserveCtrl = config
                .getComponentsByFactory("Controller.Ess.EmergencyCapacityReserve")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (emergencyReserveCtrl != null) {
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent),
                    new FormControl(null),
                );
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_SOC(essComponent),
                    new FormControl(null),
                );
            }

            const meta = new MetaComponent(config);
            if (meta != null) {
                formGroup.addControl(
                    CommonStorageSettingsComponent.FORMCONTROL_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED(essComponent),
                    new FormControl(null),
                );
            }
        }

        const singleController = SharedEssModes.getActiveSingleController(config);
        if (singleController == null) {
            return formGroup;
        }

        const rawGridSellOptimization = singleController.getPropertyFromComponent<boolean | string>(
            "gridSellOptimization",
        );
        const gridSellOptimizationEnabled = rawGridSellOptimization !== false && rawGridSellOptimization !== "false";
        formGroup.addControl(
            CommonStorageSettingsComponent.FORMCONTROL_GRID_SELL_OPTIMIZATION(singleController),
            new FormControl(gridSellOptimizationEnabled, {
                nonNullable: true,
            }),
        );

        const gridOptimizedCharge = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
            config,
            "Controller.Ess.GridOptimizedCharge",
            singleController,
        );
        if (gridOptimizedCharge != null) {
            formGroup.addControl(
                CommonStorageSettingsComponent.FORMCONTROL_GRID_OPTIMIZED_CHARGE(singleController),
                new FormControl(gridOptimizedCharge.getPropertyFromComponent<string>("mode") !== "OFF", {
                    nonNullable: true,
                }),
            );
        }

        const timeOfUse = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
            config,
            "Controller.Ess.Time-Of-Use-Tariff",
            singleController,
        );
        if (timeOfUse == null) {
            return formGroup;
        }

        const gridBuyOptimization = new FormControl(timeOfUse.getPropertyFromComponent<string>("mode") !== "OFF", {
            nonNullable: true,
        });
        formGroup.addControl(
            CommonStorageSettingsComponent.FORMCONTROL_GRID_BUY_OPTIMIZATION(singleController),
            gridBuyOptimization,
        );
        const controlMode = timeOfUse.getPropertyFromComponent<string>("controlMode");
        const gridChargeAllowed =
            config.getPropertyFromComponentId<boolean>("_meta", "isEssChargeFromGridAllowed") === true;
        const chargeFromGrid = new FormControl(
            {
                value: controlMode === "CHARGE_CONSUMPTION" || controlMode === "DISCHARGE_TO_GRID",
                disabled: gridBuyOptimization.value !== true || gridChargeAllowed === false,
            },
            { nonNullable: true },
        );
        formGroup.addControl(
            CommonStorageSettingsComponent.FORMCONTROL_CHARGE_FROM_GRID_ENABLED(singleController),
            chargeFromGrid,
        );
        gridBuyOptimization.valueChanges.pipe(takeUntil(this.stopOnDestroy)).subscribe((enabled) => {
            if (enabled === false && chargeFromGrid.value === true) {
                chargeFromGrid.setValue(false, { emitEvent: false });
                chargeFromGrid.markAsDirty();
            }
            if (enabled === true && gridChargeAllowed === true) {
                chargeFromGrid.enable({ emitEvent: false });
            } else {
                chargeFromGrid.disable({ emitEvent: false });
            }
        });

        return formGroup;
    }

    protected override async generateView(viewContext: ViewContext): Promise<OeFormlyView> {
        await this.translationsReady;
        const lines: OeFormlyField[] = [];
        const essComponents: EdgeConfig.Component[] = SharedStorage.getEssComponents(viewContext.config);
        const singleController = SharedEssModes.getActiveSingleController(viewContext.config);
        const isSohCycleVisible = viewContext.edge.roleIsAtLeast(Role.ADMIN);
        if (isSohCycleVisible) {
            this.sohDeterminationService.initializeSohTracking(viewContext.config, viewContext.edge);
        }
        for (const essComponent of essComponents) {
            const emergencyReserveCtrl =
                viewContext.config
                    .getComponentsByFactory("Controller.Ess.EmergencyCapacityReserve")
                    .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id) ?? null;
            const prepareBatteryExtensionCtrl =
                viewContext.config
                    .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
                    .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id) ?? null;
            const sohCycleLine = isSohCycleVisible
                ? this.getSohCycleLineForEss(essComponent, viewContext.config, viewContext.edge)
                : null;

            if (
                essComponents.length > 1 &&
                ((emergencyReserveCtrl != null && prepareBatteryExtensionCtrl != null) || sohCycleLine != null)
            ) {
                lines.push({
                    type: "name-line",
                    name: Name.METER_ALIAS_OR_ID(essComponent),
                });
            }

            const essLines = this.getEmergencyReserveForEss(essComponent, emergencyReserveCtrl);

            if (viewContext.edge.roleIsAtLeast(Role.INSTALLER)) {
                essLines.push(
                    ...this.getPrepareBatteryExtensionForEss(essComponent, viewContext.config, viewContext.translate),
                );
            }

            if (sohCycleLine != null) {
                essLines.push(sohCycleLine);
            }

            if (essLines.length > 0) {
                lines.push(
                    OeFormlyAdvancedFields.SECTION_TITLE_LINE(
                        viewContext.translate.instant("EDGE.INDEX.ENERGYMONITOR.STORAGE"),
                    ),
                    ...essLines,
                );
            }
        }

        if (singleController != null) {
            const translate = viewContext.translate;
            if (lines.length > 0) {
                lines.push({ type: "horizontal-line" });
            }
            lines.push(
                OeFormlyAdvancedFields.SECTION_TITLE_LINE(translate.instant("STORAGE_SETTINGS.FEED_IN_AND_GRID")),
                {
                    type: "toggle-line",
                    controlName: CommonStorageSettingsComponent.FORMCONTROL_GRID_SELL_OPTIMIZATION(singleController),
                    name: translate.instant("STORAGE_SETTINGS.FEED_IN_OPTIMIZATION"),
                },
                {
                    type: "info-line",
                    html: translate.instant("STORAGE_SETTINGS.FEED_IN_OPTIMIZATION_DESCRIPTION"),
                    lineStyle: "color: var(--ion-text-color-secondary);",
                },
            );
            const gridOptimizedChargeController = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
                viewContext.config,
                "Controller.Ess.GridOptimizedCharge",
                singleController,
            );
            if (gridOptimizedChargeController != null) {
                lines.push(
                    {
                        type: "toggle-line",
                        controlName: CommonStorageSettingsComponent.FORMCONTROL_GRID_OPTIMIZED_CHARGE(singleController),
                        name: translate.instant("STORAGE_SETTINGS.GRID_OPTIMIZED_CHARGE"),
                    },
                    {
                        type: "info-line",
                        html: translate.instant("STORAGE_SETTINGS.GRID_OPTIMIZED_CHARGE_DESCRIPTION"),
                        lineStyle: "color: var(--ion-text-color-secondary);",
                    },
                );
            }
            const timeOfUseController = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
                viewContext.config,
                "Controller.Ess.Time-Of-Use-Tariff",
                singleController,
            );
            if (timeOfUseController != null) {
                const gridBuyOptimizationControl =
                    CommonStorageSettingsComponent.FORMCONTROL_GRID_BUY_OPTIMIZATION(singleController);
                const gridChargeAllowed =
                    viewContext.config.getPropertyFromComponentId<boolean>("_meta", "isEssChargeFromGridAllowed") ===
                    true;
                lines.push(
                    { type: "horizontal-line" },
                    OeFormlyAdvancedFields.SECTION_TITLE_LINE(translate.instant("STORAGE_SETTINGS.DYNAMIC_TARIFF")),
                    {
                        type: "toggle-line",
                        controlName: gridBuyOptimizationControl,
                        name: translate.instant("STORAGE_SETTINGS.GRID_BUY_OPTIMIZATION"),
                    },
                    {
                        type: "info-line",
                        html: translate.instant("STORAGE_SETTINGS.GRID_BUY_OPTIMIZATION_DESCRIPTION"),
                        lineStyle: "color: var(--ion-text-color-secondary);",
                    },
                    {
                        type: "toggle-line",
                        controlName:
                            CommonStorageSettingsComponent.FORMCONTROL_CHARGE_FROM_GRID_ENABLED(singleController),
                        name: translate.instant("STORAGE_SETTINGS.CHARGE_FROM_GRID"),
                    },
                    {
                        type: "info-line",
                        html: translate.instant("STORAGE_SETTINGS.CHARGE_FROM_GRID_DESCRIPTION"),
                        lineStyle: "color: var(--ion-text-color-secondary);",
                    },
                    {
                        type: "card-line",
                        text: translate.instant("STORAGE_SETTINGS.GRID_PERMISSION_REQUIRED"),
                        icon: { name: "oe-info", size: "large", color: "primary" },
                        link: {
                            text: translate.instant("EDGE.INDEX.GRID.SETTINGS_LINK"),
                            callback: () => {
                                void this.navigationService.navigateAbsoluteById("grid-settings");
                            },
                        },
                        hide: (field) => field[gridBuyOptimizationControl] !== true || gridChargeAllowed === true,
                    },
                    {
                        type: "card-line",
                        text: translate.instant("STORAGE_SETTINGS.GRID_BUY_OPTIMIZATION_REQUIRED"),
                        icon: { name: "oe-info", size: "large", color: "primary" },
                        hide: (field) => field[gridBuyOptimizationControl] === true,
                    },
                );
            }
        }

        return {
            lines: lines,
            title: viewContext.translate.instant("MENU.SETTINGS"),
            useCiFont: true,
            component: new EdgeConfig.Component(),
            edge: viewContext.edge,
        };
    }

    protected override onCurrentData(currentData: CurrentData): void {
        const edge = this.service.currentEdge();
        const config = edge.getCurrentConfig();

        if (config === null) {
            return;
        }

        const essComponents = SharedStorage.getEssComponents(config);
        const isAdmin = edge.roleIsAtLeast(Role.ADMIN);
        for (const essComponent of essComponents) {
            const emergencyReserveCtrl = config
                .getComponentsByFactory("Controller.Ess.EmergencyCapacityReserve")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (emergencyReserveCtrl != null) {
                this.setFormControlSafelyWithBooleanChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent),
                    currentData,
                    new ChannelAddress(
                        emergencyReserveCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_EMERGENCY_RESERVE_ENABLED,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_SOC(essComponent),
                    currentData,
                    new ChannelAddress(
                        emergencyReserveCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_EMERGENCY_RESERVE_SOC,
                    ),
                );
            }

            const prepareBatteryExtensionCtrl = config
                .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (prepareBatteryExtensionCtrl != null) {
                this.setFormControlSafelyWithBooleanChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(essComponent),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_IS_RUNNING,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC(essComponent),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_SOC,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(essComponent),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_BUFFER(
                        essComponent,
                    ),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_BUFFER,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TERMINATION_BUFFER(
                        essComponent,
                    ),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TERMINATION_BUFFER,
                    ),
                );
                this.setFormControlSafelyWithBooleanChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                        essComponent,
                    ),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_SPECIFIED,
                    ),
                );
                this.setFormControlSafelyWithChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_EXPECTED_EPOCH_SECONDS(
                        essComponent,
                    ),
                    currentData,
                    new ChannelAddress(
                        prepareBatteryExtensionCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_EXPECTED_EPOCH_SECONDS,
                    ),
                );
            }

            const meta = new MetaComponent(config);
            if (meta != null) {
                this.setFormControlSafelyWithBooleanChannel(
                    this.form(),
                    CommonStorageSettingsComponent.FORMCONTROL_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED(essComponent),
                    currentData,
                    new ChannelAddress(
                        meta.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED,
                    ),
                );
            }

            if (!isAdmin) {
                continue;
            }
            const sohCycleCtrl = CommonStorageSettingsComponent.findEnabledSohCycleController(config, essComponent);
            if (sohCycleCtrl == null) {
                continue;
            }
            this.updateSohCycleControllerGroup(essComponent.id, sohCycleCtrl, currentData);
        }
    }

    protected override getChannelAddresses(): Promise<ChannelAddress[]> {
        const edge = this.service.currentEdge();
        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);
        const essComponents = SharedStorage.getEssComponents(config);
        const channelAddresses: ChannelAddress[] = [];
        const isAdmin = edge.roleIsAtLeast(Role.ADMIN);

        for (const essComponent of essComponents) {
            const prepareBatteryExtensionCtrl = config
                .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (prepareBatteryExtensionCtrl != null) {
                const allChannels = [
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_IS_RUNNING,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_EXPECTED_EPOCH_SECONDS,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_SOC,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_BUFFER,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TERMINATION_BUFFER,
                    CommonStorageSettingsComponent.CHANNEL_ID_PREPARE_BATTERY_EXTENSION_PROPERTY_TARGET_TIME_SPECIFIED,
                ];
                channelAddresses.push(
                    ...allChannels.map((channelId) => new ChannelAddress(prepareBatteryExtensionCtrl.id, channelId)),
                );
            }

            const emergencyReserveCtrl = config
                .getComponentsByFactory("Controller.Ess.EmergencyCapacityReserve")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (emergencyReserveCtrl != null) {
                channelAddresses.push(
                    new ChannelAddress(
                        emergencyReserveCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_EMERGENCY_RESERVE_SOC,
                    ),
                    new ChannelAddress(
                        emergencyReserveCtrl.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_EMERGENCY_RESERVE_ENABLED,
                    ),
                );
            }
            const meta = new MetaComponent(config);
            if (meta != null) {
                channelAddresses.push(
                    new ChannelAddress(
                        meta.id,
                        CommonStorageSettingsComponent.CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED,
                    ),
                );
            }

            if (!isAdmin) {
                continue;
            }
            const sohCycleCtrl = CommonStorageSettingsComponent.findEnabledSohCycleController(config, essComponent);
            if (sohCycleCtrl == null) {
                continue;
            }
            channelAddresses.push(
                ...CommonStorageSettingsComponent.CHANNEL_IDS_SOH_CYCLE.map(
                    (channelId) => new ChannelAddress(sohCycleCtrl.id, channelId),
                ),
            );
        }
        return Promise.resolve(channelAddresses);
    }

    protected override async applyChanges(
        formGroup: FormGroup,
        service: Service,
        websocket: Websocket,
        _component: EdgeConfig.Component,
        edge: Edge,
    ) {
        if (edge == null || formGroup == null) {
            return;
        }
        const updateArray: Map<string, Parameters<Edge["updateComponentConfig"]>[2]> = new Map();
        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);
        const essComponents = SharedStorage.getEssComponents(config);
        const singleController = SharedEssModes.getActiveSingleController(config);

        const requiresConfirmation = essComponents.some(
            (essComponent) =>
                FormUtils.findFormControlSafely(
                    formGroup,
                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(essComponent),
                )?.value === true,
        );

        if (requiresConfirmation) {
            const alert = await this.alertCtrl.create({
                header: this.translate.instant("EDGE.INDEX.RETROFITTING.OPTIMAL"),
                message: this.translate.instant("EDGE.INDEX.RETROFITTING.WARNING_MESSAGE"),
                inputs: [
                    {
                        type: "checkbox",
                        label: this.translate.instant("EDGE.INDEX.RETROFITTING.WARNING_CHECK"),
                        value: "confirmed",
                    },
                ],
                buttons: [
                    {
                        text: this.translate.instant("GENERAL.CANCEL"),
                        role: "cancel",
                    },
                    {
                        text: this.translate.instant("GENERAL.APPLY"),
                        role: "confirm",
                        handler: (data) => {
                            if (!data?.includes("confirmed")) {
                                return false;
                            }

                            return true;
                        },
                    },
                ],
                cssClass: "alertController",
            });

            await alert.present();

            const result = await alert.onDidDismiss();

            if (result.role !== "confirm") {
                return;
            }
        }

        for (const essComponent of essComponents) {
            const prepareBatteryExtensionCtrl = config
                .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (prepareBatteryExtensionCtrl != null) {
                const targetTime = DateTimeUtils.formatToISOZonedDateTime(
                    FormUtils.findFormControlSafely(
                        formGroup,
                        CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(essComponent),
                    )?.value ?? null,
                    DateTimeUtils.getLocaleTimeZone(),
                );
                const updateObj: Parameters<Edge["updateComponentConfig"]>[2] = [
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "isRunning",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(
                                essComponent,
                            ),
                        ),
                    ),
                    { name: "targetTime", value: targetTime },
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "targetTimeSpecified",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                                essComponent,
                            ),
                        ),
                    ),
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "targetSoc",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC(
                                essComponent,
                            ),
                        ),
                    ),
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "targetTimeBuffer",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_BUFFER(
                                essComponent,
                            ),
                        ),
                    ),
                ].filter((entry) => entry != null);
                updateArray.set(prepareBatteryExtensionCtrl.id, updateObj);
            }

            const emergencyReserveCtrl = config
                .getComponentsByFactory("Controller.Ess.EmergencyCapacityReserve")
                .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
            if (emergencyReserveCtrl != null) {
                const updateObj: Parameters<Edge["updateComponentConfig"]>[2] = [
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "isReserveSocEnabled",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent),
                        ),
                    ),
                    CommonStorageSettingsComponent.getUpdateComponentPropertyEntry(
                        "reserveSoc",
                        FormUtils.findFormControlSafely(
                            formGroup,
                            CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_SOC(essComponent),
                        ),
                    ),
                ].filter((entry) => entry != null);
                updateArray.set(emergencyReserveCtrl.id, updateObj);
            }
        }

        if (singleController != null) {
            const gridSellOptimization = FormUtils.findFormControlSafely(
                formGroup,
                CommonStorageSettingsComponent.FORMCONTROL_GRID_SELL_OPTIMIZATION(singleController),
            );
            if (gridSellOptimization?.dirty === true) {
                updateArray.set(singleController.id, [
                    { name: "gridSellOptimization", value: gridSellOptimization.value === true },
                ]);
            }

            const gridOptimizedCharge = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
                config,
                "Controller.Ess.GridOptimizedCharge",
                singleController,
            );
            if (gridOptimizedCharge != null) {
                const gridOptimizedChargeControl = FormUtils.findFormControlSafely(
                    formGroup,
                    CommonStorageSettingsComponent.FORMCONTROL_GRID_OPTIMIZED_CHARGE(singleController),
                );
                if (gridOptimizedChargeControl?.dirty === true) {
                    updateArray.set(gridOptimizedCharge.id, [
                        { name: "mode", value: gridOptimizedChargeControl.value === true ? "AUTOMATIC" : "OFF" },
                    ]);
                }
            }

            const timeOfUse = CommonStorageSettingsComponent.findEnabledControllerForSingleEss(
                config,
                "Controller.Ess.Time-Of-Use-Tariff",
                singleController,
            );
            if (timeOfUse != null) {
                const properties: Parameters<Edge["updateComponentConfig"]>[2] = [];
                const gridBuyOptimization = FormUtils.findFormControlSafely(
                    formGroup,
                    CommonStorageSettingsComponent.FORMCONTROL_GRID_BUY_OPTIMIZATION(singleController),
                );
                if (gridBuyOptimization?.dirty === true) {
                    properties.push({ name: "mode", value: gridBuyOptimization.value === true ? "AUTOMATIC" : "OFF" });
                }
                const chargeFromGrid = FormUtils.findFormControlSafely(
                    formGroup,
                    CommonStorageSettingsComponent.FORMCONTROL_CHARGE_FROM_GRID_ENABLED(singleController),
                );
                if (
                    chargeFromGrid?.dirty === true &&
                    (chargeFromGrid.enabled === true || chargeFromGrid.value === false)
                ) {
                    properties.push({
                        name: "controlMode",
                        value: chargeFromGrid.value === true ? "CHARGE_CONSUMPTION" : "DELAY_DISCHARGE",
                    });
                }
                if (properties.length > 0) {
                    updateArray.set(timeOfUse.id, properties);
                }
            }
        }

        service.startSpinner("formly-field-modal");
        try {
            for (const controllerId of updateArray.keys()) {
                const controllerProperties = updateArray.get(controllerId) ?? [];
                await edge.updateComponentConfig(websocket, controllerId, controllerProperties);
            }
            this.skipCurrentData = true;
            formGroup.markAsPristine();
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

    private getPrepareBatteryExtensionForEss(
        essComponent: EdgeConfig.Component,
        config: EdgeConfig,
        translate: TranslateService,
    ): OeFormlyField[] {
        const prepareBatteryExtensionCtrl = config
            .getComponentsByFactory("Controller.Ess.PrepareBatteryExtension")
            .find((el) => el.getPropertyFromComponent("ess.id") == essComponent.id);
        if (prepareBatteryExtensionCtrl != null) {
            return [
                {
                    type: "toggle-line",
                    controlName:
                        CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(essComponent),
                    name: translate.instant("EDGE.INDEX.RETROFITTING.OPTIMAL"),
                },
                {
                    type: "buttons-from-form-control-line",
                    buttons: [
                        {
                            name: translate.instant("EDGE.INDEX.RETROFITTING.PLANNED_EXPANSION"),
                            value: true,
                        },
                        {
                            name: translate.instant("EDGE.INDEX.RETROFITTING.INSTANT_START"),
                            value: false,
                        },
                    ],
                    controlName:
                        CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                            essComponent,
                        ),
                    hide: (field) =>
                        !field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(
                                essComponent,
                            )
                        ],
                },
                {
                    type: "date-time-line",
                    onlyFutureValuesAllowed: true,
                    defaultLabel: translate.instant("EDGE.INDEX.RETROFITTING.SELECT_A_DATE"),
                    label: (controlValue: string | number | null): string => {
                        if (typeof controlValue !== "string") {
                            return "";
                        }
                        const date = DateUtils.stringToDate(controlValue);
                        return translate.instant("EDGE.INDEX.RETROFITTING.ON_DATE_AT_TIME", {
                            date: DateTimeUtils.format(date, DateTimeFormats.DAY_MONTH_YEAR),
                            time: DateTimeUtils.format(date, DateTimeFormats.HOUR_MINUTE),
                        });
                    },
                    controlName:
                        CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(essComponent),
                    hide: (field) =>
                        !field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(
                                essComponent,
                            )
                        ] ||
                        field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                                essComponent,
                            )
                        ] != 1,
                },
                {
                    type: "info-line",
                    icon: { color: "medium", name: "information-outline", size: "large" },
                    nameCallback: (field) => {
                        const targetTimeDate = DateUtils.stringToDate(
                            field[
                                CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(
                                    essComponent,
                                )
                            ],
                        );
                        const epochSeconds =
                            field[
                                CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_EXPECTED_EPOCH_SECONDS(
                                    essComponent,
                                )
                            ];
                        const targetSoc =
                            field[
                                CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC(
                                    essComponent,
                                )
                            ];
                        const targetTimeBuffer =
                            field[
                                CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_BUFFER(
                                    essComponent,
                                )
                            ];

                        const terminationBuffer =
                            field[
                                CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TERMINATION_BUFFER(
                                    essComponent,
                                )
                            ];

                        if (epochSeconds == null || targetTimeDate == null) {
                            return translate.instant(
                                "EDGE.INDEX.RETROFITTING.INFORMATION_FOR_PLANNED_EXPANSION_INVALID_TARGET_DATE",
                                { targetSoc: targetSoc },
                            );
                        }

                        return translate.instant("EDGE.INDEX.RETROFITTING.INFORMATION_FOR_PLANNED_EXPANSION", {
                            targetDate: format(targetTimeDate, DateTimeFormats.DAY_MONTH_YEAR),
                            targetTime: format(targetTimeDate, DateTimeFormats.HOUR_MINUTE),
                            targetSoc: targetSoc,
                            targetTimeBuffer:
                                terminationBuffer == null || targetTimeBuffer == null
                                    ? null
                                    : terminationBuffer + targetTimeBuffer,
                        });
                    },
                    hide: (field) =>
                        !field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(
                                essComponent,
                            )
                        ] ||
                        field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                                essComponent,
                            )
                        ] != 1,
                    name: "",
                },
                {
                    type: "info-line",
                    nameCallback: (field) =>
                        translate.instant("EDGE.INDEX.RETROFITTING.INFORMATION_FOR_INSTANT_START", {
                            targetSoc:
                                field[
                                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_SOC(
                                        essComponent,
                                    )
                                ],
                            targetTime:
                                field[
                                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME(
                                        essComponent,
                                    )
                                ],
                            targetTimeBuffer:
                                field[
                                    CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TERMINATION_BUFFER(
                                        essComponent,
                                    )
                                ],
                        }),
                    name: "",
                    icon: {
                        name: "information-outline",
                        color: "medium",
                        size: "large",
                    },
                    hide: (field) =>
                        !field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_IS_RUNNING(
                                essComponent,
                            )
                        ] ||
                        field[
                            CommonStorageSettingsComponent.FORMCONTROL_PREPARE_BATTERY_EXTENSION_TARGET_TIME_SPECIFIED(
                                essComponent,
                            )
                        ] != 0,
                },
            ];
        }
        return [];
    }

    private getEmergencyReserveForEss(
        essComponent: EdgeConfig.Component,
        emergencyReserveCtrl: EdgeConfig.Component | null,
    ): OeFormlyField[] {
        const lines: OeFormlyField[] = [];
        if (emergencyReserveCtrl != null) {
            lines.push(
                {
                    type: "toggle-line-with-formcontrol-value",
                    controlName: CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent),
                    name: this.translate.instant("EDGE.INDEX.EMERGENCY_RESERVE.EMERGENCY_RESERVE"),
                    style: { name: { fontWeight: "600", fontSize: "medium" } },
                    togglePrefix: (value) => {
                        return Converter.STATE_IN_PERCENT(
                            value[CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_SOC(essComponent)],
                        );
                    },
                },
                {
                    type: "info-line",
                    html: this.translate.instant("EDGE.INDEX.EMERGENCY_RESERVE.INFO_FOR_EMERGENCY_RESERVE_SLIDER"),
                    lineStyle: "color: var(--ion-text-color-secondary);",
                },
                {
                    type: "range-button-from-form-control-line",
                    controlName: CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_SOC(essComponent),
                    properties: {
                        tickMin: 5,
                        tickMax: 100,
                        step: 1,
                        tickFormatter: (val) => Converter.STATE_IN_PERCENT(val),
                        pinFormatter: (val) => Converter.STATE_IN_PERCENT(val),
                    },
                    hide: (field) =>
                        field[CommonStorageSettingsComponent.FORMCONTROL_EMERGENCY_RESERVE_ENABLED(essComponent)] == 0,
                },
                ...CommonStorageSettingsComponent.getMetaIsChargeFromGridAllowedFields(
                    essComponent,
                    this.translate,
                    () => {
                        void this.navigationService.navigateAbsoluteById("grid-settings");
                    },
                ),
            );
        }

        return lines;
    }

    private getSohCycleLineForEss(
        essComponent: EdgeConfig.Component,
        config: EdgeConfig,
        edge: Edge,
    ): OeFormlyField | null {
        const sohCycleCtrl = CommonStorageSettingsComponent.findEnabledSohCycleController(config, essComponent);
        if (sohCycleCtrl == null) {
            return null;
        }

        this.ensureSohCycleControllerGroup(essComponent.id, sohCycleCtrl.id);
        const spinnerId = "soh-cycle-spinner-" + essComponent.id;
        this.service.startSpinnerTransparentBackground(spinnerId);

        return {
            type: "component-line",
            component: SohCycleSectionComponent,
            inputs: {
                component: essComponent,
                formGroup: this.sohFormGroup,
                spinnerId,
                edge,
                layout: "settings",
            },
        };
    }

    private ensureSohCycleControllerGroup(essId: string, controllerId: string): FormGroup {
        const existingControllerGroup = this.findSohCycleControllerGroup(essId);
        if (existingControllerGroup == null) {
            return this.createSohCycleControllerGroup(essId, controllerId);
        }
        if (existingControllerGroup.getRawValue().controllerId !== controllerId) {
            existingControllerGroup.patchValue({ controllerId });
        }
        return existingControllerGroup;
    }

    private findSohCycleControllerGroup(essId: string): FormGroup | null {
        const essGroup = FormUtils.findFormControlSafely(this.sohFormGroup, essId);
        const controllerGroup =
            essGroup instanceof FormGroup ? FormUtils.findFormControlSafely(essGroup, "essSohCycleController") : null;
        return controllerGroup instanceof FormGroup ? controllerGroup : null;
    }

    private createSohCycleControllerGroup(essId: string, controllerId: string): FormGroup {
        const controllerGroup = new FormGroup({
            controllerId: new FormControl(controllerId),
            enabled: new FormControl(true),
            isRunning: new FormControl<boolean | number | null>(null),
            stateMachine: new FormControl<number | null>(null),
            stateMachineDisplay: new FormControl<string>("UNKNOWN"),
            sohPercent: new FormControl<number | null>(null),
            logVerbosity: new FormControl<string | null>(null),
            measuredCapacity: new FormControl<number | null>(null),
            isBatteryBalanced: new FormControl(false),
            isMeasured: new FormControl(false),
        });
        this.sohFormGroup.setControl(
            essId,
            new FormGroup({
                essSohCycleController: controllerGroup,
            }),
        );
        return controllerGroup;
    }

    private updateSohCycleControllerGroup(
        essId: string,
        controller: EdgeConfig.Component,
        currentData: CurrentData,
    ): void {
        const controllerGroup = this.ensureSohCycleControllerGroup(essId, controller.id);
        if (controllerGroup.dirty) {
            return;
        }

        const enabledChannelValue = currentData.allComponents[controller.id + "/_PropertyEnabled"];
        const isRunning = currentData.allComponents[controller.id + "/_PropertyIsRunning"] ?? null;
        const stateMachine = currentData.allComponents[controller.id + "/StateMachine"] ?? null;
        const sohPercent = currentData.allComponents[controller.id + "/SohPercent"] ?? null;
        const logVerbosity = currentData.allComponents[controller.id + "/_PropertyLogVerbosity"] ?? null;
        const measuredCapacity = currentData.allComponents[controller.id + "/MeasuredCapacity"] ?? null;
        const isBatteryBalanced = currentData.allComponents[controller.id + "/IsBatteryBalanced"] == 1;
        const isMeasured = currentData.allComponents[controller.id + "/IsMeasured"] == 1;

        const nextValue = {
            controllerId: controller.id,
            // Keep the section visible while awaiting initial channel data.
            // An explicit null indicates an unavailable channel.
            enabled: enabledChannelValue === undefined ? true : enabledChannelValue == 1,
            isRunning,
            stateMachine,
            stateMachineDisplay: this.sohDeterminationService.getStateMachineName(stateMachine),
            sohPercent,
            logVerbosity,
            measuredCapacity,
            isBatteryBalanced,
            isMeasured,
        };
        const currentValue = controllerGroup.getRawValue();
        if (Object.entries(nextValue).some(([key, value]) => !Object.is(currentValue[key], value))) {
            controllerGroup.patchValue(nextValue);
        }
    }
}
