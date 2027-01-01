import { DestroyRef, Injector, signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { TranslateService } from "@ngx-translate/core";
import { BehaviorSubject } from "rxjs";
import { GetSchedule } from "src/app/shared/components/edge/config-components/energy/getSchedule";
import { EdgeConfig } from "src/app/shared/components/edge/edgeconfig";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { JsonrpcResponseSuccess } from "src/app/shared/jsonrpc/base";
import { ScheduleNotification } from "src/app/shared/jsonrpc/notification/schedule-notification";
import { User } from "src/app/shared/jsonrpc/shared";
import { RouteService } from "src/app/shared/service/route/route.service";
import { Service } from "src/app/shared/service/service";
import { UserService } from "src/app/shared/service/user.service";
import { Websocket } from "src/app/shared/service/websocket";
import { SharedModule } from "src/app/shared/shared.module";
import { ProductionChartComponent } from "../live/common/production/new-navigation/chart/production-chart-component";
import { ModeChartComponent } from "../live/common/storage/new-navigation/chart/mode-chart";
import { EvseScheduleModeChartComponent } from "../live/Controller/Evse/pages/forecast/chart/evse-schedule-mode-chart";
import { ScheduleComponent } from "./schedule";
import { ScheduleChartFilterComponent } from "./schedule-chart-filter";
import { ScheduleChartOrder } from "./schedule-chart-order";

const SCHEDULE_NOTIFICATION_VERSION = "2027.12.2";

describe("ScheduleComponent chart data", () => {
    const previousInjector = SharedModule.injector;

    afterEach(() => {
        SharedModule.injector = previousInjector;
    });

    async function setup(version: string, extraComponents: EdgeConfig.Component[] = []) {
        const edge = DummyConfig.dummyEdge({ version });
        const config = DummyConfig.from(DummyConfig.Component.SUM());
        for (const component of extraComponents) {
            config.components[component.id] = component;
            const factory = (config.factories[component.factoryId] ??= new EdgeConfig.Factory(component.factoryId, ""));
            factory.componentIds.push(component.id);
        }
        spyOn(edge, "getConfig").and.returnValue(new BehaviorSubject<EdgeConfig | null>(config));
        const websocket = jasmine.createSpyObj<Websocket>("websocket", ["sendStatefulRequest"]);
        websocket.sendStatefulRequest.and.resolveTo(new JsonrpcResponseSuccess("", { payload: {} }));
        const adminUser = new User("admin", "Admin", "admin", null, false, {});
        TestBed.configureTestingModule({
            providers: [
                {
                    provide: Service,
                    useValue: { websocket, currentEdge: signal(edge), getCurrentEdge: async () => edge },
                },
                { provide: TranslateService, useValue: { instant: (key: string) => key } },
                { provide: NavigationService, useValue: { headerTitle: signal(null), getIsInitialized: () => false } },
                { provide: RouteService, useValue: {} },
                { provide: DataService, useValue: { unsubscribeFromChannels: () => {} } },
                { provide: UserService, useValue: { currentUser: signal(adminUser) } },
            ],
        }).overrideComponent(ScheduleComponent, { set: { template: "", imports: [] } });
        SharedModule.injector = TestBed.inject(Injector);
        spyOn(ScheduleComponent.prototype, "subscribeChannels").and.resolveTo();
        const fixture = TestBed.createComponent(ScheduleComponent);
        await edge.subscribeScheduleWithState(websocket, fixture.debugElement.injector.get(DestroyRef));
        await fixture.whenStable();

        const productionData = () => {
            const line = fixture.componentInstance["view"]()?.lines.find(
                (line) => line.type === "component-line" && line.component === ProductionChartComponent,
            );
            return line?.type === "component-line" ? line.inputs?.["data"] : undefined;
        };
        return { edge, fixture, productionData };
    }

    const periods = (): GetSchedule.Response["result"]["data"] => [
        { timestamp: new Date().toISOString(), type: "PREDICTION", _sum: { ProductionActivePower: 1200 }, eshs: [] },
    ];

    it("adds a chart when a populated schedule follows an empty notification without another config update", async () => {
        const { edge, fixture, productionData } = await setup(SCHEDULE_NOTIFICATION_VERSION);
        edge.handleScheduleNotification(new ScheduleNotification({ status: "INACTIVE", data: [] }));
        await fixture.whenStable();
        expect(productionData()).toBeUndefined();

        const data = periods();
        edge.handleScheduleNotification(new ScheduleNotification({ status: "OPTIMIZED", data }));
        await fixture.whenStable();
        expect(productionData()).toEqual(jasmine.objectContaining({ result: { data } }));
    });

    it("loads the chart using getSchedule for edges that predate push notifications", async () => {
        const response = new GetSchedule.Response("", { data: periods() });
        const request = spyOn(GetSchedule, "getSchedule").and.resolveTo(response);
        const { productionData } = await setup("2026.9.1");
        expect(request).toHaveBeenCalledTimes(1);
        expect(productionData()).toBe(response);
    });

    it("falls back to getSchedule when subscribeSchedule fails on a newer edge", async () => {
        const response = new GetSchedule.Response("", { data: periods() });
        const request = spyOn(GetSchedule, "getSchedule").and.resolveTo(response);
        const edge = DummyConfig.dummyEdge({ version: SCHEDULE_NOTIFICATION_VERSION });
        const config = DummyConfig.from(DummyConfig.Component.SUM());
        spyOn(edge, "getConfig").and.returnValue(new BehaviorSubject<EdgeConfig | null>(config));
        const websocket = jasmine.createSpyObj<Websocket>("websocket", ["sendStatefulRequest"]);
        websocket.sendStatefulRequest.and.rejectWith(new Error("Method not found"));
        TestBed.configureTestingModule({
            providers: [
                {
                    provide: Service,
                    useValue: { websocket, currentEdge: signal(edge), getCurrentEdge: async () => edge },
                },
                { provide: TranslateService, useValue: { instant: (key: string) => key } },
                { provide: NavigationService, useValue: { headerTitle: signal(null), getIsInitialized: () => false } },
                { provide: RouteService, useValue: {} },
                { provide: DataService, useValue: { unsubscribeFromChannels: () => {} } },
                { provide: UserService, useValue: { currentUser: signal(null) } },
            ],
        }).overrideComponent(ScheduleComponent, { set: { template: "", imports: [] } });
        SharedModule.injector = TestBed.inject(Injector);
        spyOn(ScheduleComponent.prototype, "subscribeChannels").and.resolveTo();
        const fixture = TestBed.createComponent(ScheduleComponent);
        await edge.subscribeScheduleWithState(websocket, fixture.debugElement.injector.get(DestroyRef));
        await fixture.whenStable();

        const line = fixture.componentInstance["view"]()?.lines.find(
            (l) => l.type === "component-line" && l.component === ProductionChartComponent,
        );
        expect(request).toHaveBeenCalled();
        expect(line?.type === "component-line" ? line.inputs?.["data"] : undefined).toBe(response);
    });

    it("renders a mode chart for each enabled Evse.Controller.Single with schedule data", async () => {
        const evse0 = new EdgeConfig.Component(
            "ctrlEvseSingle0",
            "Wallbox Garage",
            true,
            true,
            "Evse.Controller.Single",
            {},
        );
        const evse1 = new EdgeConfig.Component(
            "ctrlEvseSingle1",
            "Wallbox Carport",
            true,
            true,
            "Evse.Controller.Single",
            {},
        );
        const evseDisabled = new EdgeConfig.Component(
            "ctrlEvseSingle2",
            "Wallbox Disabled",
            false,
            true,
            "Evse.Controller.Single",
            {},
        );
        const { edge, fixture } = await setup(SCHEDULE_NOTIFICATION_VERSION, [evse0, evse1, evseDisabled]);

        const data: GetSchedule.Response["result"]["data"] = [
            {
                timestamp: new Date().toISOString(),
                type: "PREDICTION",
                _sum: { ProductionActivePower: 1200 },
                eshs: [
                    { id: "ctrlEvseSingle0", mode: 2 },
                    { id: "ctrlEvseSingle2", mode: 1 },
                ],
            },
        ];
        edge.handleScheduleNotification(new ScheduleNotification({ status: "OPTIMIZED", data }));
        await fixture.whenStable();

        const lines = fixture.componentInstance["view"]()?.lines ?? [];
        const evseCharts = lines.filter(
            (line) => line.type === "component-line" && line.component === EvseScheduleModeChartComponent,
        );
        expect(evseCharts.length).toBe(1);
        expect(evseCharts[0].type === "component-line" ? evseCharts[0].inputs?.["componentId"] : undefined).toBe(
            "ctrlEvseSingle0",
        );
        expect(lines).toContain(jasmine.objectContaining({ type: "name-line", name: "Wallbox Garage" }));
        expect(lines).not.toContain(jasmine.objectContaining({ type: "name-line", name: "Wallbox Carport" }));
        expect(lines).not.toContain(jasmine.objectContaining({ type: "name-line", name: "Wallbox Disabled" }));
    });

    it("passes required modeSource input to ModeChartComponent when a mode controller is configured", async () => {
        const touController = new EdgeConfig.Component(
            "ctrlEssTimeOfUseTariff0",
            "Time-Of-Use Tariff",
            true,
            true,
            "Controller.Ess.Time-Of-Use-Tariff",
            {},
        );
        const { edge, fixture } = await setup(SCHEDULE_NOTIFICATION_VERSION, [touController]);

        edge.handleScheduleNotification(new ScheduleNotification({ status: "OPTIMIZED", data: periods() }));
        await fixture.whenStable();

        const lines = fixture.componentInstance["view"]()?.lines ?? [];
        const modeChart = lines.find((line) => line.type === "component-line" && line.component === ModeChartComponent);
        expect(modeChart).toBeDefined();
        expect(modeChart?.type === "component-line" ? modeChart.inputs?.["modeSource"] : undefined).toEqual(
            jasmine.objectContaining({ component: touController }),
        );
    });

    it("toggles chart line visibility via the chart filter", async () => {
        const { edge, fixture } = await setup(SCHEDULE_NOTIFICATION_VERSION);
        const data: GetSchedule.Response["result"]["data"] = [
            {
                timestamp: new Date().toISOString(),
                type: "PREDICTION",
                _sum: { ProductionActivePower: 1200, ConsumptionActivePower: 800 },
                eshs: [],
            },
        ];
        edge.handleScheduleNotification(new ScheduleNotification({ status: "OPTIMIZED", data }));
        await fixture.whenStable();

        const lines = fixture.componentInstance["view"]()?.lines ?? [];
        const filterLine = lines.find(
            (line) => line.type === "component-line" && line.component === ScheduleChartFilterComponent,
        );
        expect(filterLine).toBeDefined();

        const onToggle =
            filterLine?.type === "component-line"
                ? (filterLine.inputs?.["onToggle"] as (id: string) => void)
                : undefined;
        const productionLine = lines.find(
            (line) => line.type === "component-line" && line.component === ProductionChartComponent,
        );
        const consumptionLine = lines.find((line) => line.type === "name-line" && line.name === "GENERAL.CONSUMPTION");

        expect(productionLine?.hide?.(fixture.componentInstance["form"]().value)).toBeFalse();
        expect(consumptionLine?.hide?.(fixture.componentInstance["form"]().value)).toBeFalse();

        onToggle?.("production");
        expect(productionLine?.hide?.(fixture.componentInstance["form"]().value)).toBeTrue();
        expect(consumptionLine?.hide?.(fixture.componentInstance["form"]().value)).toBeFalse();

        onToggle?.("production");
        expect(productionLine?.hide?.(fixture.componentInstance["form"]().value)).toBeFalse();
    });

    it("reorders chart sections via onReorder and preserves the order", async () => {
        const { edge, fixture } = await setup(SCHEDULE_NOTIFICATION_VERSION);
        const data: GetSchedule.Response["result"]["data"] = [
            {
                timestamp: new Date().toISOString(),
                type: "PREDICTION",
                _sum: { ProductionActivePower: 1200, ConsumptionActivePower: 800, EssSoc: 50 },
                eshs: [],
            },
        ];
        edge.handleScheduleNotification(new ScheduleNotification({ status: "OPTIMIZED", data }));
        await fixture.whenStable();

        const getChartNames = () =>
            (fixture.componentInstance["view"]()?.lines ?? [])
                .filter((line) => line.type === "name-line")
                .map((line) => (line.type === "name-line" ? line.name : ""));

        expect(getChartNames()).toEqual(["GENERAL.PRODUCTION", "GENERAL.CONSUMPTION", "GENERAL.SOC"]);

        const filterLine = (fixture.componentInstance["view"]()?.lines ?? []).find(
            (line) => line.type === "component-line" && line.component === ScheduleChartFilterComponent,
        );
        const onReorder =
            filterLine?.type === "component-line"
                ? (filterLine.inputs?.["onReorder"] as (orderedIds: string[]) => void)
                : undefined;

        onReorder?.(["soc", "production", "consumption"]);
        await fixture.whenStable();

        expect(getChartNames()).toEqual(["GENERAL.SOC", "GENERAL.PRODUCTION", "GENERAL.CONSUMPTION"]);
    });
});

describe("ScheduleChartOrder", () => {
    it("applies custom order, appends unknown sections at the end, and resets state", () => {
        const chartOrder = new ScheduleChartOrder();
        const sections = [{ id: "a" }, { id: "b" }, { id: "c" }];

        expect(chartOrder.applyOrder(sections)).toEqual(sections);
        expect(chartOrder.hasCustomOrder()).toBeFalse();

        chartOrder.reorder(["c", "missing", "a"]);
        expect(chartOrder.hasCustomOrder()).toBeTrue();
        expect(chartOrder.applyOrder(sections)).toEqual([{ id: "c" }, { id: "a" }, { id: "b" }]);

        expect(chartOrder.toggleHidden("a")).toEqual(["a"]);
        expect(chartOrder.toggleHidden("a")).toEqual([]);
        chartOrder.toggleHidden("b");

        chartOrder.reset();
        expect(chartOrder.hiddenCharts()).toEqual([]);
        expect(chartOrder.order()).toEqual([]);
        expect(chartOrder.hasCustomOrder()).toBeFalse();
    });
});
