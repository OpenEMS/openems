import { Injector } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { CHART_LINE, DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { OeFormlyViewTester } from "src/app/shared/components/shared/testing/tester";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { Unit } from "src/app/shared/components/stats/stats";
import { Edge, EdgeConfig } from "src/app/shared/shared";
import { Mode, WorkMode } from "src/app/shared/type/general";
import { Role } from "src/app/shared/type/role";
import { ControllerIoHeatingElementChartComponent } from "../chart/chart";
import { ControllerHeatingElementHistoryComponent } from "./new-navigation";

const OLD_EDGE_VERSION = "2026.2.0";

function createHeatingElementComponent(properties: Record<string, unknown> = {}): EdgeConfig.Component {
    return new EdgeConfig.Component("ctrlIoHeatingElement0", "Heizstab", true, true, "Controller.Io.HeatingElement", {
        mode: Mode.AUTOMATIC,
        workMode: WorkMode.TIME,
        defaultLevel: "LEVEL_1",
        minTime: 1,
        endTime: "15:00",
        numberOfHeatingElements: "ONE",
        ...properties,
    });
}

function createEdge(version: string = OLD_EDGE_VERSION): Edge {
    return DummyConfig.dummyEdge({ role: Role.OWNER, version });
}

describe("Controller.Io.HeatingElement - History", () => {
    let testContext: TestContext;

    beforeEach(async () => {
        testContext = await TestingUtils.sharedSetup();
    });

    it("generateView() renders pickdate, chart, and stats-line with level durations and enabled consumption meter", async () => {
        const component = createHeatingElementComponent({ mode: Mode.AUTOMATIC, "meter.id": "meter0" });
        const meter = DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter0", "Heizstab Zähler");
        const config = DummyConfig.convertDummyEdgeConfigToRealEdgeConfig(DummyConfig.from(meter));
        config.components[component.id] = component;
        const edge = createEdge();
        spyOn(edge, "getCurrentConfig").and.returnValue(config);
        const sendRequestSpy = spyOn(edge, "sendRequest").and.returnValue(
            Promise.resolve({
                result: {
                    data: {
                        "ctrlIoHeatingElement0/Level1CumulatedTime": 3600,
                        "ctrlIoHeatingElement0/Level2CumulatedTime": 5400,
                        "ctrlIoHeatingElement0/Level3CumulatedTime": 0,
                        "meter0/ActiveProductionEnergy": 2500,
                    },
                },
            } as never),
        );
        spyOn(testContext.service, "currentEdge").and.returnValue(edge);

        const view = await ControllerHeatingElementHistoryComponent.generateView(TestBed.inject(Injector), component);

        expect(sendRequestSpy).toHaveBeenCalledTimes(1);
        const sentRequest = sendRequestSpy.calls.mostRecent().args[1] as unknown as { params: { channels: string[] } };
        expect(sentRequest.params.channels).toEqual([
            "ctrlIoHeatingElement0/Level1CumulatedTime",
            "ctrlIoHeatingElement0/Level2CumulatedTime",
            "ctrlIoHeatingElement0/Level3CumulatedTime",
            "meter0/ActiveProductionEnergy",
        ]);

        expect(OeFormlyViewTester.apply(view, {})).toEqual({
            title: "Heizstab",
            lines: [
                CHART_LINE(PickDateStandaloneComponent),
                CHART_LINE(ControllerIoHeatingElementChartComponent),
                {
                    type: "stats-line",
                    stats: [
                        {
                            name: testContext.translate.instant("EDGE.HISTORY.ACTIVE_DURATION_WITH_LEVEL", {
                                level: 1,
                            }),
                            value: [{ value: 1, unit: Unit.HOURS }],
                        },
                        {
                            name: testContext.translate.instant("EDGE.HISTORY.ACTIVE_DURATION_WITH_LEVEL", {
                                level: 2,
                            }),
                            value: [
                                { value: 1, unit: Unit.HOURS },
                                { value: 30, unit: Unit.MINUTES },
                            ],
                        },
                        {
                            name: testContext.translate.instant("EDGE.HISTORY.ACTIVE_DURATION_WITH_LEVEL", {
                                level: 3,
                            }),
                            value: [{ value: 0, unit: Unit.HOURS }],
                        },
                        {
                            name: testContext.translate.instant("GENERAL.CONSUMPTION"),
                            value: 2.5,
                            unit: Unit.KILO_WATT_HOURS,
                            digitsInfo: "1.0-1",
                        },
                    ],
                },
            ],
        });
    });

    it("generateView() omits stats-line when historic energy request fails", async () => {
        const component = createHeatingElementComponent({ mode: Mode.AUTOMATIC });
        const edge = createEdge();
        spyOn(edge, "getCurrentConfig").and.returnValue(DummyConfig.from());
        spyOn(edge, "sendRequest").and.returnValue(Promise.reject(new Error("timeout")));
        spyOn(testContext.service, "currentEdge").and.returnValue(edge);

        const view = await ControllerHeatingElementHistoryComponent.generateView(TestBed.inject(Injector), component);

        expect(OeFormlyViewTester.apply(view, {})).toEqual({
            title: "Heizstab",
            lines: [CHART_LINE(PickDateStandaloneComponent), CHART_LINE(ControllerIoHeatingElementChartComponent)],
        });
    });

    it("generateView() omits stats-line when no current edge is available", async () => {
        const component = createHeatingElementComponent();
        spyOn(testContext.service, "currentEdge").and.returnValue(null as unknown as Edge);

        const view = await ControllerHeatingElementHistoryComponent.generateView(TestBed.inject(Injector), component);

        expect(OeFormlyViewTester.apply(view, {})).toEqual({
            title: "Heizstab",
            lines: [CHART_LINE(PickDateStandaloneComponent), CHART_LINE(ControllerIoHeatingElementChartComponent)],
        });
    });
});
