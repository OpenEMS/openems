import { GetSchedule } from "src/app/shared/components/edge/config-components/energy/getSchedule";
import { Component, DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { NavigationTree } from "src/app/shared/components/navigation/shared";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { TimeOfUseTariffUtils, Utils } from "src/app/shared/utils/utils";
import globalEn from "src/assets/i18n/en.json";
import { ModeChartComponent } from "../new-navigation/chart/mode-chart";
import { EssMode, EssModeSource, SharedEssModes } from "./ess-mode";
import { SharedStorage } from "./shared";

describe("Storage mode translations", () => {
    let testContext: TestContext;

    beforeEach(async () => {
        testContext = await TestingUtils.sharedSetup();
        testContext.translate.setTranslation("en", globalEn, true);
        testContext.translate.use("en");
    });

    it("uses single controller when enabled in beta", () => {
        const source = SharedEssModes.getSource(config("BETA", true));

        expect(source?.type).toBe("single-controller");
    });

    it("keeps legacy controller when single controller is installed in stable", () => {
        const source = SharedEssModes.getSource(config("STABLE", true));

        expect(source?.type).toBe("time-of-use-tariff");
    });

    it("keeps legacy controller when single controller is disabled in beta", () => {
        const source = SharedEssModes.getSource(config("BETA", false));

        expect(source?.type).toBe("time-of-use-tariff");
    });

    it("keeps legacy controller when single controller is not installed", () => {
        const source = SharedEssModes.getSource(config("BETA", null));

        expect(source?.type).toBe("time-of-use-tariff");
    });

    it("keeps legacy live labels when single controller translations are loaded", () => {
        const getSingleModeLabel = SharedEssModes.createModeLabelConverter(testContext.translate);
        const legacyLabel = Utils.CONVERT_TIME_OF_USE_TARIFF_STATE(testContext.translate);

        expect(getSingleModeLabel(EssMode.ChargeFromGrid50)).toBe("Charging from the grid");
        expect(legacyLabel(TimeOfUseTariffUtils.State.ChargeGrid)).toBe("Charge from grid");
        expect(getSingleModeLabel(EssMode.DelayCharge)).toBe("Delayed charging");
        expect(legacyLabel(TimeOfUseTariffUtils.State.DelayCharge)).toBe("Delay charge");
        expect(getSingleModeLabel(EssMode.ForceCharge)).toBe("Manual charging");
        expect(getSingleModeLabel(EssMode.ForceDischarge)).toBe("Manual discharging");
        expect(getSingleModeLabel(EssMode.FuseProtection)).toBe("Fuse protection");
        expect(legacyLabel(TimeOfUseTariffUtils.State.FuseProtection)).toBe("Fuse protection");
    });

    it("uses single controller labels in chart when active in beta", () => {
        const source = SharedEssModes.getSource(config("BETA", true));
        if (source == null) {
            throw new Error("Expected an active mode source");
        }

        const datasets = ModeChartComponent.getDatasets(
            schedule(source, EssMode.ChargeFromGrid50),
            source,
            testContext.translate,
        );

        expect(datasets.map((dataset) => dataset.label)).toEqual(["Charging from the grid"]);
    });

    it("keeps legacy chart labels when single controller translations are already loaded", () => {
        const source = SharedEssModes.getSource(config("STABLE", true));
        if (source == null) {
            throw new Error("Expected an active mode source");
        }

        const datasets = ModeChartComponent.getDatasets(
            schedule(source, TimeOfUseTariffUtils.State.ChargeGrid),
            source,
            testContext.translate,
        );

        expect(datasets.map((dataset) => dataset.label)).toEqual(["Charge from grid"]);
    });

    it("includes force charge and force discharge in mode chart with grid charge/discharge colors", () => {
        const source = SharedEssModes.getSource(config("BETA", true));
        if (source == null) {
            throw new Error("Expected an active mode source");
        }

        const chargeDatasets = ModeChartComponent.getDatasets(
            schedule(source, EssMode.ForceCharge),
            source,
            testContext.translate,
        );
        const dischargeDatasets = ModeChartComponent.getDatasets(
            schedule(source, EssMode.ForceDischarge),
            source,
            testContext.translate,
        );
        const definitions = SharedEssModes.getModeDefinitions(testContext.translate);

        expect(chargeDatasets.map((d) => ({ label: d.label, color: d.color }))).toEqual([
            { label: "Manual charging", color: definitions[EssMode.ChargeFromGrid100].color },
        ]);
        expect(dischargeDatasets.map((d) => ({ label: d.label, color: d.color }))).toEqual([
            { label: "Manual discharging", color: definitions[EssMode.DischargeToGrid].color },
        ]);
    });

    it("includes fuse protection in mode chart with fuse protection color", () => {
        const singleSource = SharedEssModes.getSource(config("BETA", true));
        const legacySource = SharedEssModes.getSource(config("STABLE", true));
        if (singleSource == null || legacySource == null) {
            throw new Error("Expected active mode sources");
        }

        const singleDatasets = ModeChartComponent.getDatasets(
            schedule(singleSource, EssMode.FuseProtection),
            singleSource,
            testContext.translate,
        );
        const legacyDatasets = ModeChartComponent.getDatasets(
            schedule(legacySource, TimeOfUseTariffUtils.State.FuseProtection),
            legacySource,
            testContext.translate,
        );
        const definitions = SharedEssModes.getModeDefinitions(testContext.translate);

        expect(singleDatasets.map((d) => ({ label: d.label, color: d.color }))).toEqual([
            { label: "Fuse protection", color: definitions[EssMode.FuseProtection].color },
        ]);
        expect(legacyDatasets.map((d) => ({ label: d.label, color: d.color }))).toEqual([
            { label: "Fuse protection", color: definitions[EssMode.FuseProtection].color },
        ]);
    });

    it("shows time-of-use tariff in storage navigation when no single controller is installed", () => {
        const edgeConfig = config("STABLE", null, true);
        const storageTree = new NavigationTree(
            ...SharedStorage.getNavigationTree(DummyConfig.dummyEdge({}), testContext.translate, edgeConfig),
        );

        expect(storageTree.children.some((child) => child.id === "ctrlTimeOfUse0")).toBeTrue();
    });

    it("hides time-of-use tariff in storage navigation when disabled", () => {
        const edgeConfig = config("STABLE", null, false);
        const storageTree = new NavigationTree(
            ...SharedStorage.getNavigationTree(DummyConfig.dummyEdge({}), testContext.translate, edgeConfig),
        );

        expect(storageTree.children.some((child) => child.id === "ctrlTimeOfUse0")).toBeFalse();
    });

    it("hides time-of-use tariff in storage navigation when single controller is active in beta", () => {
        const edgeConfig = config("BETA", true, true);
        const storageTree = new NavigationTree(
            ...SharedStorage.getNavigationTree(DummyConfig.dummyEdge({}), testContext.translate, edgeConfig),
        );

        expect(storageTree.children.some((child) => child.id === "ctrlTimeOfUse0")).toBeFalse();
    });
});

function config(environment: "BETA" | "STABLE", singleEnabled: boolean | null, timeOfUseEnabled: boolean = true) {
    const components: Component[] = [
        {
            id: "_meta",
            alias: "Meta",
            factory: { id: "Core.Meta", natureIds: [] },
            properties: { environment },
        },
        {
            id: "ctrlTimeOfUse0",
            alias: "Time of use",
            factory: { id: "Controller.Ess.Time-Of-Use-Tariff", natureIds: [] },
            properties: { enabled: timeOfUseEnabled },
        },
    ];
    if (singleEnabled != null) {
        components.push(
            DummyConfig.Component.ESS_CONTROLLER_SINGLE("ctrlSingle0", "Single", { enabled: singleEnabled }),
        );
    }
    return DummyConfig.from(...components);
}

function schedule(source: EssModeSource, mode: number): GetSchedule.Response {
    return new GetSchedule.Response("test", {
        data: [
            {
                timestamp: new Date().toISOString(),
                type: "HISTORY",
                _sum: {},
                eshs: [{ id: source.component.id, mode }],
            },
        ],
    });
}
