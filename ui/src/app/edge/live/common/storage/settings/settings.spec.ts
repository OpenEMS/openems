import { signal } from "@angular/core";
import { FormGroup } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { Component as DummyComponent, DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { OeFormlyField } from "src/app/shared/components/shared/oe-formly-component";
import { ChannelAddress, CurrentData, EdgeConfig } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { SohCycleSectionComponent } from "../../soh/components/soh-cycle-section/soh-cycle-section";
import { SohDeterminationService } from "../../soh/service/soh-determination.service";
import { CommonStorageSettingsComponent } from "./settings";

describe("CommonStorageSettingsComponent battery extension hold time", () => {
    const controllerId = "ctrlPrepareBatteryExtension0";
    const essConfig = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
    essConfig.properties["enabled"] = true;
    const controller = DummyConfig.Component.CONTROLLER_ESS_PREPARE_BATTERY_EXTENSION(controllerId);
    controller.properties["ess.id"] = "ess0";
    controller.properties["enabled"] = true;
    const config = DummyConfig.from(essConfig, controller);
    let instance: CommonStorageSettingsComponent;
    let translate: jasmine.SpyObj<TranslateService>;

    beforeEach(() => {
        instance = Object.create(CommonStorageSettingsComponent.prototype);
        translate = jasmine.createSpyObj<TranslateService>("TranslateService", ["instant"]);
        translate.instant.and.returnValue("");
        const edge = DummyConfig.dummyEdge({});
        spyOn(edge, "getCurrentConfig").and.returnValue(config);
        Object.assign(instance, { service: { currentEdge: () => edge } });
    });

    function renderInfo(planned: boolean, terminationBuffer: number, targetTimeBuffer: number): void {
        const ess = config.getComponentSafely("ess0");
        AssertionUtils.assertIsDefined(ess);
        const lines = instance["getPrepareBatteryExtensionForEss"](ess, config, translate);
        const infoLines = lines.filter((line) => line.type === "info-line");
        const line = infoLines[planned ? 0 : 1];
        if (line?.nameCallback == null) {
            throw new Error("Battery extension information line is missing");
        }
        line.nameCallback({
            "ess0-prepareBatteryExtensionTargetSoc": 30,
            "ess0-prepareBatteryExtensionTargetTime": "2026-12-01T10:00:00+01:00",
            "ess0-prepareBatteryExtensionExpectedStartEpochSeconds": 1796100000,
            "ess0-prepareBatteryExtensionTargetTimeBuffer": targetTimeBuffer,
            "ess0-prepareBatteryExtensionTerminationBuffer": terminationBuffer,
        });
    }

    it("shows the termination buffer for an immediate start", () => {
        renderInfo(false, 120, 30);
        expect(translate.instant).toHaveBeenCalledWith(
            "EDGE.INDEX.RETROFITTING.INFORMATION_FOR_INSTANT_START",
            jasmine.objectContaining({ targetSoc: 30, targetTimeBuffer: 120 }),
        );
    });

    it("adds the planning buffer for a planned extension", () => {
        renderInfo(true, 120, 30);
        expect(translate.instant).toHaveBeenCalledWith(
            "EDGE.INDEX.RETROFITTING.INFORMATION_FOR_PLANNED_EXPANSION",
            jasmine.objectContaining({ targetSoc: 30, targetTimeBuffer: 150 }),
        );
    });

    it("uses configured values instead of hardcoded defaults", () => {
        renderInfo(true, 45, 15);
        expect(translate.instant).toHaveBeenCalledWith(
            "EDGE.INDEX.RETROFITTING.INFORMATION_FOR_PLANNED_EXPANSION",
            jasmine.objectContaining({ targetTimeBuffer: 60 }),
        );
    });

    it("subscribes to the termination buffer", async () => {
        expect(await instance["getChannelAddresses"]()).toContain(
            new ChannelAddress(controllerId, "_PropertyTerminationBuffer"),
        );
    });

    it("subscribes to the target soc only once", async () => {
        const channelAddresses = await instance["getChannelAddresses"]();
        expect(
            channelAddresses.filter(
                (address) => address.toString() === new ChannelAddress(controllerId, "_PropertyTargetSoc").toString(),
            ),
        ).toHaveSize(1);
    });
});

describe("CommonStorageSettingsComponent SoH determination", () => {
    function createSohController(id: string, essId: string, enabled: boolean): DummyComponent {
        return {
            id,
            alias: id,
            factory: { id: "Controller.Ess.SoH.Cycle" as DummyComponent["factory"]["id"], natureIds: [] },
            properties: {
                enabled,
                "ess.id": essId,
            },
            isEnabled: enabled,
        };
    }

    function createInstance(config: EdgeConfig, role: Role) {
        const instance: CommonStorageSettingsComponent = Object.create(CommonStorageSettingsComponent.prototype);
        const translate = jasmine.createSpyObj<TranslateService>("TranslateService", ["instant"]);
        translate.instant.and.callFake((key: string) => key);
        const edge = DummyConfig.dummyEdge({ role });
        spyOn(edge, "getCurrentConfig").and.returnValue(config);
        const sohDeterminationService = jasmine.createSpyObj<SohDeterminationService>("SohDeterminationService", [
            "initializeSohTracking",
            "getStateMachineName",
        ]);
        sohDeterminationService.getStateMachineName.and.returnValue("IDLE");
        const service = {
            currentEdge: () => edge,
            startSpinnerTransparentBackground: jasmine.createSpy("startSpinnerTransparentBackground"),
        };
        Object.assign(instance, {
            service,
            translate,
            sohDeterminationService,
            sohFormGroup: new FormGroup({}),
            translationsReady: Promise.resolve(),
            form: signal(new FormGroup({})),
        });
        return { instance, edge, translate, sohDeterminationService, service };
    }

    function createSingleController(): DummyComponent {
        return {
            id: "ctrlEssSingle0",
            alias: "ctrlEssSingle0",
            factory: { id: "Ess.Controller.Single" as DummyComponent["factory"]["id"], natureIds: [] },
            properties: { enabled: true, "ess.id": "ess0" },
            isEnabled: true,
        };
    }

    function createBetaMeta(): DummyComponent {
        return {
            id: "_meta",
            alias: "_meta",
            factory: { id: "Core.Meta" as DummyComponent["factory"]["id"], natureIds: [] },
            properties: { environment: "BETA" },
        };
    }

    const STORAGE_TITLE = "EDGE.INDEX.ENERGYMONITOR.STORAGE";
    const FEED_IN_TITLE = "STORAGE_SETTINGS.FEED_IN_AND_GRID";

    function indexOfNameLine(lines: OeFormlyField[], name: string): number {
        return lines.findIndex((line) => line.type === "name-line" && line.name === name);
    }

    function indexOfSohLine(lines: OeFormlyField[]): number {
        return lines.findIndex((line) => line.type === "component-line" && line.component === SohCycleSectionComponent);
    }

    it("renders SohCycleSectionComponent in the STORAGE group after battery extension for ADMIN", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const emergencyReserve = DummyConfig.Component.CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE({
            id: "ctrlEmergencyCapacityReserve0",
            essId: "ess0",
        });
        emergencyReserve.properties["enabled"] = true;
        const prepareBatteryExtension =
            DummyConfig.Component.CONTROLLER_ESS_PREPARE_BATTERY_EXTENSION("ctrlPrepareBatteryExtension0");
        prepareBatteryExtension.properties["ess.id"] = "ess0";
        const sohCtrl = createSohController("ctrlEssSohCycle0", "ess0", true);
        const config = DummyConfig.from(
            createBetaMeta(),
            ess0,
            emergencyReserve,
            prepareBatteryExtension,
            sohCtrl,
            createSingleController(),
        );

        const { instance, edge, translate, sohDeterminationService } = createInstance(config, Role.ADMIN);
        const view = await instance["generateView"]({ edge, config, translate, user: null });
        const lines = view.lines;

        expect(sohDeterminationService.initializeSohTracking).toHaveBeenCalledWith(config, edge);
        const storageTitleIndex = indexOfNameLine(lines, STORAGE_TITLE);
        const batteryExtensionIndex = lines.findIndex(
            (line) => line.type === "toggle-line" && line.name === "EDGE.INDEX.RETROFITTING.OPTIMAL",
        );
        const sohIndex = indexOfSohLine(lines);
        const feedInTitleIndex = indexOfNameLine(lines, FEED_IN_TITLE);

        expect(storageTitleIndex).toBeGreaterThanOrEqual(0);
        expect(batteryExtensionIndex).toBeGreaterThan(storageTitleIndex);
        expect(sohIndex).toBeGreaterThan(batteryExtensionIndex);
        expect(feedInTitleIndex).toBeGreaterThan(sohIndex);
        expect(lines.slice(storageTitleIndex, sohIndex).some((line) => line.type === "horizontal-line")).toBe(false);
        expect(lines[sohIndex + 1]?.type).toBe("horizontal-line");

        const sohLine = lines[sohIndex];
        if (sohLine.type !== "component-line") {
            fail("SoH line must be a component-line");
            return;
        }
        expect(sohLine.inputs?.["component"]).toBe(config.getComponentSafely("ess0"));
        expect(sohLine.inputs?.["edge"]).toBe(edge);
        expect(sohLine.inputs?.["layout"]).toBe("settings");
        expect(sohLine.inputs?.["formGroup"]).toBe(instance["sohFormGroup"]);
        expect(sohLine.inputs?.["formGroup"]).not.toBe(instance["form"]());
    });

    it("keeps SohCycleSectionComponent in the STORAGE group without optional storage settings", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const sohCtrl = createSohController("ctrlEssSohCycle0", "ess0", true);
        const config = DummyConfig.from(createBetaMeta(), ess0, sohCtrl, createSingleController());

        const { instance, edge, translate } = createInstance(config, Role.ADMIN);
        const view = await instance["generateView"]({ edge, config, translate, user: null });
        const lines = view.lines;

        expect(indexOfNameLine(lines, STORAGE_TITLE)).toBe(0);
        expect(indexOfSohLine(lines)).toBe(1);
        expect(lines[2]?.type).toBe("horizontal-line");
        expect(indexOfNameLine(lines, FEED_IN_TITLE)).toBe(3);
    });

    it("hides SoH section and skips SoH channel subscriptions for non-ADMIN roles", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const sohCtrl = createSohController("ctrlEssSohCycle0", "ess0", true);
        const config = DummyConfig.from(ess0, sohCtrl);

        const { instance, edge, translate, sohDeterminationService } = createInstance(config, Role.INSTALLER);
        const view = await instance["generateView"]({ edge, config, translate, user: null });
        const channels = await instance["getChannelAddresses"]();

        expect(sohDeterminationService.initializeSohTracking).not.toHaveBeenCalled();
        expect(view.lines.some((line) => line.type === "component-line")).toBe(false);
        expect(channels.some((address) => address.componentId === "ctrlEssSohCycle0")).toBe(false);
    });

    it("hides SoH section when Controller.Ess.SoH.Cycle is disabled", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const sohCtrl = createSohController("ctrlEssSohCycle0", "ess0", false);
        const config = DummyConfig.from(ess0, sohCtrl);

        const { instance, edge, translate } = createInstance(config, Role.ADMIN);
        const view = await instance["generateView"]({ edge, config, translate, user: null });
        const channels = await instance["getChannelAddresses"]();

        expect(view.lines.some((line) => line.type === "component-line")).toBe(false);
        expect(channels.some((address) => address.componentId === "ctrlEssSohCycle0")).toBe(false);
    });

    it("renders a name-line per ESS when multiple ESS exist", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const ess1 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess1");
        ess1.properties["enabled"] = true;
        const sohCtrl0 = createSohController("ctrlEssSohCycle0", "ess0", true);
        const sohCtrl1 = createSohController("ctrlEssSohCycle1", "ess1", true);
        const config = DummyConfig.from(ess0, ess1, sohCtrl0, sohCtrl1);

        const { instance, edge, translate } = createInstance(config, Role.ADMIN);
        const view = await instance["generateView"]({ edge, config, translate, user: null });

        const types = view.lines.map((line) =>
            line.type === "name-line" && line.name === STORAGE_TITLE ? "storage-title" : line.type,
        );
        expect(types).toEqual([
            "name-line",
            "storage-title",
            "component-line",
            "name-line",
            "storage-title",
            "component-line",
        ]);
    });

    it("subscribes to SoH channels and updates detached sohFormGroup on currentData", async () => {
        const ess0 = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess0.properties["enabled"] = true;
        const sohCtrl = createSohController("ctrlEssSohCycle0", "ess0", true);
        const config = DummyConfig.from(ess0, sohCtrl);

        const { instance } = createInstance(config, Role.ADMIN);
        const channels = await instance["getChannelAddresses"]();
        expect(channels).toContain(new ChannelAddress("ctrlEssSohCycle0", "_PropertyIsRunning"));
        expect(channels).toContain(new ChannelAddress("ctrlEssSohCycle0", "MeasuredCapacity"));

        const currentData = {
            allComponents: {
                "ctrlEssSohCycle0/_PropertyEnabled": 1,
                "ctrlEssSohCycle0/_PropertyIsRunning": 0,
                "ctrlEssSohCycle0/_PropertyLogVerbosity": "DEBUG_LOG",
                "ctrlEssSohCycle0/StateMachine": 1,
                "ctrlEssSohCycle0/SohPercent": 96,
                "ctrlEssSohCycle0/MeasuredCapacity": 10500,
                "ctrlEssSohCycle0/IsBatteryBalanced": 1,
                "ctrlEssSohCycle0/IsMeasured": 1,
            },
        } as unknown as CurrentData;

        instance["onCurrentData"](currentData);

        const sohControllerValue = instance["sohFormGroup"].get("ess0.essSohCycleController")?.value;
        expect(sohControllerValue).toEqual(
            jasmine.objectContaining({
                controllerId: "ctrlEssSohCycle0",
                enabled: true,
                isRunning: 0,
                logVerbosity: "DEBUG_LOG",
                stateMachine: 1,
                stateMachineDisplay: "IDLE",
                sohPercent: 96,
                measuredCapacity: 10500,
                isBatteryBalanced: true,
                isMeasured: true,
            }),
        );
        expect(instance["form"]().dirty).toBe(false);
    });

    it("emits SoH form changes only when normalized currentData changes", () => {
        const ess = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        ess.properties["enabled"] = true;
        const controller = createSohController("ctrlEssSohCycle0", "ess0", true);
        const { instance } = createInstance(DummyConfig.from(ess, controller), Role.ADMIN);
        const data: CurrentData = {
            allComponents: {
                "ctrlEssSohCycle0/_PropertyIsRunning": 0,
                "ctrlEssSohCycle0/SohPercent": 96,
            },
        };

        instance["onCurrentData"](data);
        const changes = jasmine.createSpy("changes");
        instance["sohFormGroup"].valueChanges.subscribe(changes);
        const sohPercent = FormUtils.findFormControlSafely(instance["sohFormGroup"], "sohPercent");
        AssertionUtils.assertIsDefined(sohPercent);

        instance["onCurrentData"]({ allComponents: { ...data.allComponents, "ctrlEssSohCycle0/_PropertyEnabled": 1 } });
        expect(changes).not.toHaveBeenCalled();

        instance["onCurrentData"]({ allComponents: { ...data.allComponents, "ctrlEssSohCycle0/SohPercent": 97 } });
        expect(changes).toHaveBeenCalledTimes(1);
        expect(sohPercent.value).toBe(97);

        instance["sohFormGroup"].get("ess0.essSohCycleController")?.markAsDirty();
        instance["onCurrentData"]({ allComponents: { ...data.allComponents, "ctrlEssSohCycle0/SohPercent": 98 } });
        expect(changes).toHaveBeenCalledTimes(1);
        expect(sohPercent.value).toBe(97);
    });

    it("emits when the SoH controller changes even if its channel values are unchanged", () => {
        const ess = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
        const config = DummyConfig.from(
            ess,
            createSohController("ctrlEssSohCycle0", "ess0", true),
            createSohController("ctrlEssSohCycle1", "ess0", true),
        );
        const { instance } = createInstance(config, Role.ADMIN);
        const firstController = config.getComponentSafely("ctrlEssSohCycle0");
        const secondController = config.getComponentSafely("ctrlEssSohCycle1");
        AssertionUtils.assertIsDefined(firstController);
        AssertionUtils.assertIsDefined(secondController);
        const data: CurrentData = { allComponents: {} };

        instance["updateSohCycleControllerGroup"]("ess0", firstController, data);
        const changes = jasmine.createSpy("changes");
        instance["sohFormGroup"].valueChanges.subscribe(changes);
        instance["updateSohCycleControllerGroup"]("ess0", secondController, data);

        expect(changes).toHaveBeenCalledTimes(1);
        const controllerId = FormUtils.findFormControlSafely(instance["sohFormGroup"], "controllerId");
        AssertionUtils.assertIsDefined(controllerId);
        expect(controllerId.value).toBe("ctrlEssSohCycle1");
    });
});
