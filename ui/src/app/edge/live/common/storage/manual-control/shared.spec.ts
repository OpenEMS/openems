import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { NavigationTree } from "src/app/shared/components/navigation/shared";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { Converter } from "src/app/shared/components/shared/converter";
import { OeFormlyField } from "src/app/shared/components/shared/oe-formly-component";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { EdgeConfig } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { EssMode } from "../shared/ess-mode";
import de from "../shared/i18n/de.json";
import { SharedStorage } from "../shared/shared";
import { EssOneShotFormModel, SharedEssOneShot } from "./shared";

function baseModel(overrides: Partial<EssOneShotFormModel> = {}): EssOneShotFormModel {
    return {
        oneShotType: "MANUAL",
        manualDirection: "CHARGE",
        manualPower: 3000,
        smartEndTime: "07:00",
        targetSoc: 100,
        hasActiveTask: false,
        activeTaskType: null,
        activeStatusText: "",
        activePowerText: "",
        activeEndTimeText: "",
        activeTargetSocText: "",
        isEssChargeFromGridAllowed: true,
        isEssDischargeToGridAllowed: true,
        ...overrides,
    };
}

describe("SharedEssOneShot", () => {
    let testContext: TestContext;

    beforeEach(async () => {
        testContext = await TestingUtils.sharedSetup();
        testContext.translate.setTranslation("de", de, true);
        testContext.translate.use("de");
    });

    it("identifies ManualOneShot and SmartOneShot tasks via type guards", () => {
        const manual: JsCalendar.Task<Record<string, unknown>> = {
            "@type": "Task",
            uid: "abc",
            start: "2026-11-27T12:00:00",
            duration: "PT24H",
            recurrenceRules: [],
            "openems.io:payload": { class: "ManualOneShot", direction: "CHARGE", power: 3000, targetSoc: 80 },
        };
        const smart: JsCalendar.Task<Record<string, unknown>> = {
            "@type": "Task",
            uid: "smart1",
            start: "2026-11-27T22:00:00",
            duration: "PT9H",
            recurrenceRules: [],
            "openems.io:payload": { class: "SmartOneShot", direction: "CHARGE", targetSoc: 90 },
        };
        const wrongType: JsCalendar.Task<Record<string, unknown>> = {
            "@type": "Task",
            uid: "def",
            start: "2026-11-27T12:00:00",
            recurrenceRules: [],
            "openems.io:payload": { class: "OtherType", direction: "CHARGE", power: 3000, targetSoc: 80 },
        };
        const invalidDirection: JsCalendar.Task<Record<string, unknown>> = {
            "@type": "Task",
            uid: "ghi",
            start: "2026-11-27T12:00:00",
            recurrenceRules: [],
            "openems.io:payload": { class: "ManualOneShot", direction: "BALANCING", power: 3000, targetSoc: 80 },
        };

        expect(SharedEssOneShot.isManualOneShotTask(manual)).toBeTrue();
        expect(SharedEssOneShot.isSmartOneShotTask(manual)).toBeFalse();
        expect(SharedEssOneShot.isOneShotTask(manual)).toBeTrue();

        expect(SharedEssOneShot.isSmartOneShotTask(smart)).toBeTrue();
        expect(SharedEssOneShot.isManualOneShotTask(smart)).toBeFalse();
        expect(SharedEssOneShot.isOneShotTask(smart)).toBeTrue();

        expect(SharedEssOneShot.isOneShotTask(wrongType)).toBeFalse();
        expect(SharedEssOneShot.isOneShotTask(invalidDirection)).toBeFalse();
    });

    it("builds a PT24H ManualOneShot task with rounded power and targetSoc", () => {
        const task = SharedEssOneShot.buildManualOneShotTask("CHARGE", 4500.4, 84.6, new Date(2026, 10, 27, 13, 15, 0));

        expect(task.duration).toBe("PT24H");
        expect(task.start).toBe("2026-11-27T13:15:00");
        expect(task["openems.io:payload"]).toEqual({
            class: "ManualOneShot",
            direction: "CHARGE",
            power: 4500,
            targetSoc: 85,
        });
    });

    it("builds a SmartOneShot task targeting the next occurrence of the selected time", () => {
        // Same day: 15:00 -> 18:30 = PT3H30M
        const sameDay = SharedEssOneShot.buildSmartOneShotTask("18:30", 80, new Date(2026, 10, 27, 15, 0, 0));
        expect(sameDay).not.toBeNull();
        expect(sameDay?.start).toBe("2026-11-27T15:00:00");
        expect(sameDay?.duration).toBe("PT3H30M");
        expect(sameDay?.["openems.io:payload"]).toEqual({
            class: "SmartOneShot",
            direction: "CHARGE",
            targetSoc: 80,
        });
        expect(SharedEssOneShot.computeSmartTaskEndTimeText(sameDay!)).toBe("18:30");

        // Next day wrap-around: 15:00 -> tomorrow 07:00 = PT16H
        const nextDay = SharedEssOneShot.buildSmartOneShotTask(
            "2026-11-27T07:00:00",
            95,
            new Date(2026, 10, 27, 15, 0, 0),
        );
        expect(nextDay?.duration).toBe("PT16H");
        expect(SharedEssOneShot.computeSmartTaskEndTimeText(nextDay!)).toBe("07:00");

        // Exact 24h wrap-around: 15:00 -> tomorrow 15:00 = P1D
        const fullDay = SharedEssOneShot.buildSmartOneShotTask("15:00", 100, new Date(2026, 10, 27, 15, 0, 0));
        expect(fullDay?.duration).toBe("P1D");
        expect(SharedEssOneShot.computeSmartTaskEndTimeText(fullDay!)).toBe("15:00");

        // Invalid time returns null
        expect(SharedEssOneShot.buildSmartOneShotTask("invalid", 80)).toBeNull();
    });

    it("marks all form controls as ignored so the global floating save button stays hidden", () => {
        const fg = SharedEssOneShot.getFormGroup();
        const manualPower = FormUtils.findFormControlSafely(fg, "manualPower");
        manualPower?.setValue(5000);
        manualPower?.markAsDirty();

        expect(FormUtils.hasDirtyNonIgnoredControls(fg)).toBeFalse();
    });

    it("builds Formly view with Charge/Discharge buttons and hides Smart selector without TimeOfUseTariff", () => {
        const component = new EdgeConfig.Component(
            "ctrlEssSingle0",
            "Ess Single",
            true,
            false,
            "Ess.Controller.Single",
            { "ess.id": "ess0" },
        );
        const edge = DummyConfig.dummyEdge({ role: Role.OWNER });

        const view = SharedEssOneShot.getFormlyView(testContext.translate, component, edge, "ess0", "W", {
            onStart: () => {},
            onCancel: () => {},
            navigateToGridSettings: () => {},
            navigateToStorageSettings: () => {},
        });

        const typeButtonsLine = view.lines.find(
            (line): line is OeFormlyField.ButtonsFromFormControlLine =>
                line.type === "buttons-from-form-control-line" && line.controlName === "oneShotType",
        );
        expect(typeButtonsLine).toBeUndefined();

        const infoLines = view.lines.filter((line) => line.type === "info-line");
        // 0: manual info, 1: power limit info
        expect(infoLines.length).toBe(2);
        expect(infoLines[0].hide?.(baseModel({ oneShotType: "MANUAL" }))).toBeFalse();

        const directionSelectLine = view.lines.find(
            (line): line is OeFormlyField.SelectLine =>
                line.type === "select-line" && line.controlName === "manualDirection",
        );
        expect(directionSelectLine).toBeDefined();
        expect(directionSelectLine?.options.map((o) => o.value)).toEqual(["CHARGE", "DISCHARGE"]);

        const startLine = view.lines.find(
            (line): line is OeFormlyField.ButtonFromFormControlLine =>
                line.type === "button-from-form-control-line" && line.button.value === "start",
        );
        expect(startLine?.button.name).toBe("Starten");

        const stopLine = view.lines.find(
            (line): line is OeFormlyField.ButtonFromFormControlLine =>
                line.type === "button-from-form-control-line" && line.button.value === "cancel",
        );
        expect(stopLine?.button.name).toBe("Stoppen");
    });

    it("shows Smart selector when TimeOfUseTariff is installed and warns if grid charging is disabled", () => {
        const component = new EdgeConfig.Component(
            "ctrlEssSingle0",
            "Ess Single",
            true,
            false,
            "Ess.Controller.Single",
            { "ess.id": "ess0" },
        );
        const edge = DummyConfig.dummyEdge({ role: Role.OWNER });
        const touComponent = DummyConfig.Component.CONTROLLER_ESS_TIME_OF_USE_TARIFF("ctrlApiTimeOfUseTariff0");
        touComponent.properties = {
            enabled: true,
            "ess.id": "ess0",
            mode: "AUTOMATIC",
            controlMode: "DELAY_DISCHARGE",
        };
        touComponent.isEnabled = true;
        const edgeConfig = DummyConfig.from(
            DummyConfig.Component.ESS_CONTROLLER_SINGLE("ctrlEssSingle0", "Ess Single"),
            touComponent,
        );
        spyOn(edge, "getCurrentConfig").and.returnValue(edgeConfig);

        const view = SharedEssOneShot.getFormlyView(testContext.translate, component, edge, "ess0", "W", {
            onStart: () => {},
            onCancel: () => {},
            navigateToGridSettings: () => {},
            navigateToStorageSettings: () => {},
        });

        const typeButtonsLine = view.lines.find(
            (line): line is OeFormlyField.ButtonsFromFormControlLine =>
                line.type === "buttons-from-form-control-line" && line.controlName === "oneShotType",
        );
        expect(typeButtonsLine?.buttons.map((b) => b.value)).toEqual(["MANUAL", "SMART"]);

        const startLine = view.lines.find(
            (line): line is Extract<OeFormlyField<EssOneShotFormModel>, { type: "button-from-form-control-line" }> =>
                line.type === "button-from-form-control-line" && line.button.value === "start",
        );
        const isStartDisabled = (model: EssOneShotFormModel) =>
            typeof startLine?.button.disabled === "function"
                ? startLine.button.disabled(model)
                : startLine?.button.disabled;
        const findInfoByHtml = (html: string) =>
            view.lines.find((line) => line.type === "info-line" && line.html === html);
        const manualInfoLine = findInfoByHtml(de.STORAGE_MANUAL_CONTROL.MANUAL_INFO);
        const smartInfoLine = findInfoByHtml(de.STORAGE_MANUAL_CONTROL.SMART_INFO);
        const powerLimitInfoLine = findInfoByHtml(de.STORAGE_MANUAL_CONTROL.POWER_LIMIT_INFO);

        expect(manualInfoLine?.hide?.(baseModel({ oneShotType: "MANUAL" }))).toBeFalse();
        expect(smartInfoLine?.hide?.(baseModel({ oneShotType: "MANUAL" }))).toBeTrue();
        expect(powerLimitInfoLine?.hide?.(baseModel({ oneShotType: "MANUAL" }))).toBeFalse();
        expect(manualInfoLine?.hide?.(baseModel({ oneShotType: "SMART" }))).toBeTrue();
        expect(smartInfoLine?.hide?.(baseModel({ oneShotType: "SMART" }))).toBeFalse();
        expect(powerLimitInfoLine?.hide?.(baseModel({ oneShotType: "SMART" }))).toBeTrue();

        const findCardByText = (text: string) =>
            view.lines.find((line) => line.type === "card-line" && line.text === text);
        const chargeGridCard = findCardByText(
            testContext.translate.instant("EDGE.INDEX.GRID.CHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
        );
        const dischargeGridCard = findCardByText(
            testContext.translate.instant("EDGE.INDEX.GRID.DISCHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
        );
        const smartTariffCard = findCardByText(de.STORAGE_MANUAL_CONTROL.SMART_TARIFF_REQUIRED);

        const smartBlockedByTariff = baseModel({ oneShotType: "SMART" });
        expect(startLine?.hide?.(smartBlockedByTariff)).toBeFalse();
        expect(isStartDisabled(smartBlockedByTariff)).toBeTrue();
        expect(chargeGridCard?.hide?.(smartBlockedByTariff)).toBeTrue();
        expect(dischargeGridCard?.hide?.(smartBlockedByTariff)).toBeTrue();
        expect(smartTariffCard?.hide?.(smartBlockedByTariff)).toBeFalse();
    });

    it("disables start button and shows grid permission card when grid permission is disallowed", () => {
        const component = new EdgeConfig.Component(
            "ctrlEssSingle0",
            "Ess Single",
            true,
            false,
            "Ess.Controller.Single",
            { "ess.id": "ess0" },
        );
        const edge = DummyConfig.dummyEdge({ role: Role.OWNER });
        const view = SharedEssOneShot.getFormlyView(testContext.translate, component, edge, "ess0", "W", {
            onStart: () => {},
            onCancel: () => {},
            navigateToGridSettings: () => {},
            navigateToStorageSettings: () => {},
        });

        const startLine = view.lines.find(
            (line): line is Extract<OeFormlyField<EssOneShotFormModel>, { type: "button-from-form-control-line" }> =>
                line.type === "button-from-form-control-line" && line.button.value === "start",
        );
        const isStartDisabled = (model: EssOneShotFormModel) =>
            typeof startLine?.button.disabled === "function"
                ? startLine.button.disabled(model)
                : startLine?.button.disabled;
        const findCardByText = (text: string) =>
            view.lines.find((line) => line.type === "card-line" && line.text === text);
        const chargeGridCard = findCardByText(
            testContext.translate.instant("EDGE.INDEX.GRID.CHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
        );
        const dischargeGridCard = findCardByText(
            testContext.translate.instant("EDGE.INDEX.GRID.DISCHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
        );
        const cardLines = view.lines.filter((line) => line.type === "card-line");
        expect(cardLines.length).toBe(3);

        const blockedChargeModel = baseModel({ isEssChargeFromGridAllowed: false });
        expect(startLine?.hide?.(blockedChargeModel)).toBeFalse();
        expect(isStartDisabled(blockedChargeModel)).toBeTrue();
        expect(chargeGridCard?.hide?.(blockedChargeModel)).toBeFalse();
        expect(dischargeGridCard?.hide?.(blockedChargeModel)).toBeTrue();

        const blockedDischargeModel = baseModel({
            manualDirection: "DISCHARGE",
            isEssDischargeToGridAllowed: false,
        });
        expect(startLine?.hide?.(blockedDischargeModel)).toBeFalse();
        expect(isStartDisabled(blockedDischargeModel)).toBeTrue();
        expect(chargeGridCard?.hide?.(blockedDischargeModel)).toBeTrue();
        expect(dischargeGridCard?.hide?.(blockedDischargeModel)).toBeFalse();

        const allowedChargeModel = baseModel({ isEssChargeFromGridAllowed: true });
        expect(startLine?.hide?.(allowedChargeModel)).toBeFalse();
        expect(isStartDisabled(allowedChargeModel)).toBeFalse();
        expect(chargeGridCard?.hide?.(allowedChargeModel)).toBeTrue();
        expect(dischargeGridCard?.hide?.(allowedChargeModel)).toBeTrue();

        const activeChargeModel = baseModel({ hasActiveTask: true, activeTaskType: "MANUAL" });
        for (const card of cardLines) {
            expect(card.hide?.(activeChargeModel)).toBeTrue();
        }
    });

    it("hides creation controls when a task is active and formats negative charge power positively", () => {
        const component = new EdgeConfig.Component(
            "ctrlEssSingle0",
            "Ess Single",
            true,
            false,
            "Ess.Controller.Single",
            { "ess.id": "ess0" },
        );
        const edge = DummyConfig.dummyEdge({ role: Role.OWNER });
        const view = SharedEssOneShot.getFormlyView(testContext.translate, component, edge, "ess0", "W", {
            onStart: () => {},
            onCancel: () => {},
            navigateToGridSettings: () => {},
            navigateToStorageSettings: () => {},
        });

        const activeModel = baseModel({
            hasActiveTask: true,
            activeTaskType: "MANUAL",
            activeStatusText: "Manuelle Beladung",
            activePowerText: "3 kW",
            activeTargetSocText: "100 %",
        });

        const directionLine = view.lines.find(
            (line): line is Extract<OeFormlyField<EssOneShotFormModel>, { type: "select-line" }> =>
                line.type === "select-line" && line.controlName === "manualDirection",
        );
        expect(directionLine?.options.map((o) => o.value)).toEqual(["CHARGE", "DISCHARGE"]);
        const powerLine = view.lines.find((line) => line.type === "input-line" && line.controlName === "manualPower");
        const socSliderLine = view.lines.find(
            (line) => line.type === "range-button-from-form-control-line" && line.controlName === "targetSoc",
        );
        const startLine = view.lines.find(
            (line) => line.type === "button-from-form-control-line" && line.button.value === "start",
        );
        const stopLine = view.lines.find(
            (line) => line.type === "button-from-form-control-line" && line.button.value === "cancel",
        );
        const currentPowerLine = view.lines.find(
            (line): line is Extract<OeFormlyField<EssOneShotFormModel>, { type: "channel-line" }> =>
                line.type === "channel-line" && line.channel.startsWith("ess0/") && !line.channel.endsWith("/Soc"),
        );

        expect(directionLine?.hide?.(activeModel)).toBeTrue();
        expect(powerLine?.hide?.(activeModel)).toBeTrue();
        expect(socSliderLine?.hide?.(activeModel)).toBeTrue();
        expect(startLine?.hide?.(activeModel)).toBeTrue();
        expect(stopLine?.hide?.(activeModel)).toBeFalse();
        expect(currentPowerLine?.hide?.(activeModel)).toBeFalse();
        expect(currentPowerLine?.hide?.({ ...activeModel, hasActiveTask: false })).toBeTrue();
        expect(currentPowerLine?.converter?.(-3000)).toBe(`${Converter.POSITIVE_POWER_IN_KILO_WATT(3000)} (Beladung)`);
        expect(currentPowerLine?.converter?.(2470)).toBe(`${Converter.POSITIVE_POWER_IN_KILO_WATT(2470)} (Entladung)`);
        expect(currentPowerLine?.converter?.(0)).toBe(Converter.POSITIVE_POWER_IN_KILO_WATT(0));
    });

    it("formats active status text with actual controller mode when overridden", () => {
        const chargeTask = SharedEssOneShot.buildManualOneShotTask("CHARGE", 3000, 100);
        const dischargeTask = SharedEssOneShot.buildManualOneShotTask("DISCHARGE", 3000, 20);
        const smartTask = SharedEssOneShot.buildSmartOneShotTask("07:00", 80, new Date(2026, 10, 27, 22, 0, 0))!;

        expect(SharedEssOneShot.formatActiveStatusText(testContext.translate, chargeTask, EssMode.ForceCharge)).toBe(
            "Manuelle Beladung",
        );
        expect(SharedEssOneShot.formatActiveStatusText(testContext.translate, chargeTask, EssMode.FuseProtection)).toBe(
            "Manuelle Beladung (Sicherungsschutz)",
        );
        expect(SharedEssOneShot.formatActiveStatusText(testContext.translate, chargeTask, null)).toBe(
            "Manuelle Beladung",
        );
        expect(
            SharedEssOneShot.formatActiveStatusText(testContext.translate, dischargeTask, EssMode.ForceDischarge),
        ).toBe("Manuelle Entladung");
        expect(
            SharedEssOneShot.formatActiveStatusText(
                testContext.translate,
                dischargeTask,
                EssMode.EmergencyCapacityReserve,
            ),
        ).toBe("Manuelle Entladung (Notstromvorhaltung)");
        expect(SharedEssOneShot.formatActiveStatusText(testContext.translate, smartTask, EssMode.FuseProtection)).toBe(
            "Smartes Beladen (Sicherungsschutz)",
        );

        const channels = SharedEssOneShot.getChannelAddresses("ess0", null, "ctrlEssSingle0");
        expect(channels.map((c) => c.toString())).toContain("ctrlEssSingle0/ActualMode");
    });

    it("formats active one-shot summary text for SmartOneShot and ManualOneShot tasks", () => {
        const smartJson = JSON.stringify([
            {
                "@type": "Task",
                start: "2026-12-01T22:00:00",
                duration: "PT9H",
                "openems.io:payload": { class: "SmartOneShot", direction: "CHARGE", targetSoc: 80 },
            },
        ]);
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, smartJson)).toBe(
            "Einmalige smarte Beladung aktiv: Ziel 80 % bis 07:00 Uhr",
        );

        const manualChargeJson = JSON.stringify([
            {
                "@type": "Task",
                start: "2026-12-01T10:00:00",
                duration: "PT24H",
                "openems.io:payload": { class: "ManualOneShot", direction: "CHARGE", power: 3000, targetSoc: 90 },
            },
        ]);
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, manualChargeJson)).toBe(
            `Einmalige manuelle Beladung aktiv: Ziel 90 % mit ${Converter.POSITIVE_POWER_IN_KILO_WATT(3000)}`,
        );

        const manualDischargeJson = JSON.stringify([
            {
                "@type": "Task",
                start: "2026-12-01T10:00:00",
                duration: "PT24H",
                "openems.io:payload": { class: "ManualOneShot", direction: "DISCHARGE", power: 2500, targetSoc: 20 },
            },
        ]);
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, manualDischargeJson)).toBe(
            `Einmalige manuelle Entladung aktiv: Ziel 20 % mit ${Converter.POSITIVE_POWER_IN_KILO_WATT(2500)}`,
        );

        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, JSON.parse(smartJson))).toBe(
            "Einmalige smarte Beladung aktiv: Ziel 80 % bis 07:00 Uhr",
        );
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, [])).toBeNull();
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, "[]")).toBeNull();
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, null)).toBeNull();
        expect(SharedEssOneShot.getActiveOneShotStatusText(testContext.translate, "not-json")).toBeNull();
    });

    it("gates storage manual-control navigation on minimum Edge version 2026.12.2", () => {
        const metaComponent = DummyConfig.Component.META();
        metaComponent.properties = { environment: "BETA" };
        const edgeConfig = DummyConfig.from(
            metaComponent,
            DummyConfig.Component.ESS_CONTROLLER_SINGLE("ctrlEssSingle0", "Ess Single"),
        );

        const hasManualControlNode = (version: string): boolean => {
            const tree = new NavigationTree(
                ...SharedStorage.getNavigationTree(
                    DummyConfig.dummyEdge({ version }),
                    testContext.translate,
                    edgeConfig,
                ),
            );
            return tree.children.some((child) => child.id === "storage-manual-control");
        };

        expect(hasManualControlNode("2026.12.1")).toBeFalse();
        expect(hasManualControlNode("2026.12.2-SNAPSHOT")).toBeTrue();
        expect(hasManualControlNode("2026.12.2")).toBeTrue();
    });
});
