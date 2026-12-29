import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ChronoUnit } from "src/app/edge/history/shared";
import { Component, DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { OeChartTester } from "src/app/shared/components/shared/testing/tester";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { QueryHistoricTimeseriesDataRequest } from "src/app/shared/jsonrpc/request/queryHistoricTimeseriesDataRequest";
import { QueryHistoricTimeseriesDataResponse } from "src/app/shared/jsonrpc/response/queryHistoricTimeseriesDataResponse";
import { QueryHistoricTimeseriesEnergyResponse } from "src/app/shared/jsonrpc/response/queryHistoricTimeseriesEnergyResponse";
import { ChartConstants, Logger, Service } from "src/app/shared/shared";
import { ChartAxis } from "src/app/shared/utils/utils";
import globalEn from "src/assets/i18n/en.json";
import { EssMode } from "../../shared/ess-mode";
import { StorageModePriceChartComponent } from "./mode-price-chart";

describe("Storage mode price history", () => {
    let context: TestContext;

    beforeEach(async () => {
        const route = TestingUtils.TestModuleMetadata.setActivatedRoute("ess0");
        context = await TestingUtils.mergeSetup<TestContext>([
            {
                name: "service",
                provider: Service,
                metadata: {
                    imports: route.imports,
                    providers: [
                        ...(route.providers ?? []),
                        Logger,
                        {
                            provide: NavigationService,
                            useValue: { position: signal(null) },
                        },
                    ],
                },
            },
        ]);
        context.translate.setTranslation("en", globalEn, true);
        context.translate.use("en");
    });

    it("uses actual Single modes and preserves zero and negative prices", () => {
        const view = chart(
            [EssMode.Balancing, EssMode.DelayDischarge, EssMode.ChargeFromGrid50, EssMode.EmergencyCapacityReserve],
            [200, 0, -50, 100],
        );
        expect(dataset(view, "Self-consumption optimization")).toEqual([20, null, null, null]);
        expect(dataset(view, "Delayed discharging")).toEqual([null, 0, null, null]);
        expect(dataset(view, "Charging from the grid")).toEqual([null, null, -5, null]);
        expect(dataset(view, "Emergency capacity reserve")).toEqual([null, null, null, 10]);
        expect(dataset(view, "Delayed charging")).toBeUndefined();
        expect(dataset(view, "Discharging to the grid")).toBeUndefined();
    });

    it("uses height one only for missing prices", () => {
        const view = chart([EssMode.Balancing, EssMode.Balancing, EssMode.Balancing], [null, 0, 100]);
        expect(dataset(view, "Self-consumption optimization")).toEqual([1, 0, 10]);
    });

    it("shows modes when the price channel is absent", () => {
        expect(dataset(chart([EssMode.Balancing, EssMode.DelayCharge]), "Delayed charging")).toEqual([null, 1]);
    });

    it("leaves missing, unknown, undefined and zero modes empty without legend entries", () => {
        const view = chart([null, 999, EssMode.Undefined, EssMode.Zero, EssMode.Balancing], [100, 100, 100, 100, 100]);
        expect(dataset(view, "Unknown mode")).toBeUndefined();
        expect(dataset(view, "No charging or discharging")).toBeUndefined();
        expect(dataset(view, "Self-consumption optimization")).toEqual([null, null, null, null, 10]);
        const bars = StorageModePriceChartComponent.getChartData(context.translate, config())
            .output({ Mode: [null, 999, EssMode.Undefined, EssMode.Zero], Price: [10, 10, 10, 10] })
            .filter((value) => value.custom?.type === "bar");
        expect(bars.every((value) => value.converter().every((price: number | null) => price == null))).toBeTrue();
    });

    it("does not invent modes when historical mode data is absent", () => {
        const data = StorageModePriceChartComponent.getChartData(context.translate, config());
        expect(
            data
                .output({ Price: [10, 20] })
                .filter((value) => value.custom?.type === "bar")
                .every((value) => value.converter().length === 0),
        ).toBeTrue();
    });

    for (const [environment, enabled] of [
        ["STABLE", true],
        ["BETA", false],
        ["BETA", "false"],
        ["BETA", null],
    ] as const) {
        it(`does not request mode history for ${environment} with Single enabled=${enabled}`, () => {
            const data = StorageModePriceChartComponent.getChartData(context.translate, config(environment, enabled));
            expect(data.input).toEqual([]);
        });
    }

    it("accepts enabled as a string from the Edge configuration", () => {
        const data = StorageModePriceChartComponent.getChartData(context.translate, config("BETA", "true"));
        expect(data.input[0].powerChannel?.toString()).toBe("ctrlSingle0/ActualMode");
    });

    it("uses the established colors for Single modes", () => {
        const data = StorageModePriceChartComponent.getChartData(context.translate, config());
        const reserve = data
            .output({ Mode: [EssMode.EmergencyCapacityReserve] })
            .find((value) => value.name === "Emergency capacity reserve");
        expect(reserve?.color).toBe(ChartConstants.Colors.ESS_MODE_EMERGENCY_CAPACITY_RESERVE);

        const forceOutput = data.output({
            Mode: [EssMode.ForceCharge, EssMode.ForceDischarge, EssMode.FuseProtection],
        });
        const forceCharge = forceOutput.find((value) => value.name === "Manual charging");
        const forceDischarge = forceOutput.find((value) => value.name === "Manual discharging");
        const fuseProtection = forceOutput.find((value) => value.name === "Fuse protection");
        expect(forceCharge?.color).toBe(ChartConstants.Colors.ESS_MODE_CHARGE_FROM_GRID);
        expect(forceDischarge?.color).toBe(ChartConstants.Colors.ESS_MODE_DISCHARGE_TO_GRID);
        expect(fuseProtection?.color).toBe(ChartConstants.Colors.ESS_MODE_FUSE_PROTECTION);
    });

    it("requests quarter-hourly history and renders fallback prices", async () => {
        const edgeConfig = config();
        const edge = DummyConfig.dummyEdge({});
        spyOn(context.service, "getCurrentEdge").and.resolveTo(edge);
        spyOn(context.service, "getConfig").and.resolveTo(edgeConfig);
        const sendRequest = spyOn(edge, "sendRequest").and.resolveTo(
            new QueryHistoricTimeseriesDataResponse("test", {
                timestamps: ["2026-11-16T10:00:00Z"],
                data: { "ctrlSingle0/ActualMode": [EssMode.Balancing], "_sum/GridBuyPrice": [null] },
            }),
        );
        const fixture = TestBed.createComponent(StorageModePriceChartComponent);
        const component = fixture.componentInstance;
        const loaded = new Promise<void>((resolve) => component.setChartConfig.subscribe(() => resolve()));

        component.ngOnInit();
        await loaded;

        const request = sendRequest.calls.mostRecent().args[1];
        expect(request instanceof QueryHistoricTimeseriesDataRequest).toBeTrue();
        if (request instanceof QueryHistoricTimeseriesDataRequest) {
            expect(request.params).toEqual(
                jasmine.objectContaining({
                    resolution: { unit: ChronoUnit.Type.MINUTES, value: 15 },
                    channels: ["ctrlSingle0/ActualMode", "_sum/GridBuyPrice", "_sum/GridActivePower"],
                }),
            );
        }
        const bar = component.datasets.find((value) => value.label?.startsWith("Self-consumption optimization"));
        expect(bar?.data).toEqual([1]);
        expect(
            component.datasets.some((value) => value.label?.startsWith(context.translate.instant("GENERAL.SOC"))),
        ).toBeFalse();
        expect(component.options?.scales?.["x"]?.grid?.offset).toBeFalse();
        expect(component.options?.scales?.[ChartAxis.LEFT]?.min).toBe(0);
        expect(component.options?.scales?.[ChartAxis.LEFT]?.max).toBe(1);
        expect(component.options?.scales?.[ChartAxis.LEFT]?.display).toBeFalse();
        fixture.destroy();
    });

    function chart(modes: (number | null)[], prices?: (number | null)[]) {
        const edgeConfig = config();
        const timestamps = modes.map((_, index) => new Date(Date.UTC(2026, 10, 16, 10, index * 15)).toISOString());
        const response = new QueryHistoricTimeseriesDataResponse("test", {
            timestamps,
            data: {
                "ctrlSingle0/ActualMode": modes,
                ...(prices == null ? {} : { "_sum/GridBuyPrice": prices }),
            },
        });
        return OeChartTester.apply(
            StorageModePriceChartComponent.getChartData(context.translate, edgeConfig),
            "line",
            {
                dataChannelWithValues: response,
                energyChannelWithValues: new QueryHistoricTimeseriesEnergyResponse("test", { data: {} }),
            },
            context,
            edgeConfig,
        );
    }

    function dataset(view: OeChartTester.View, name: string) {
        return view.datasets.data.find((value) => typeof value.label === "string" && value.label.startsWith(name))
            ?.value;
    }
});

function config(environment = "BETA", enabled: boolean | string | null = true) {
    const components: Component[] = [
        {
            id: "_meta",
            alias: "Meta",
            factory: { id: "Core.Meta", natureIds: [] },
            properties: { environment, currency: "EUR" },
        },
    ];
    if (enabled != null) {
        components.push(
            DummyConfig.Component.ESS_CONTROLLER_SINGLE("ctrlSingle0", "Single", { enabled, ess_id: "ess0" }),
        );
    }
    return DummyConfig.convertDummyEdgeConfigToRealEdgeConfig(DummyConfig.from(...components));
}
