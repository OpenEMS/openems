import { Injector, ModelSignal, signal } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { RangeChangeEventDetail } from "@ionic/core";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { EdgeConfig } from "src/app/shared/components/edge/edgeconfig";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { RouteService } from "src/app/shared/service/route/route.service";
import { Service } from "src/app/shared/service/service";
import { EvseSmartPayload } from "./evse-payloads";
import { EvseSmartPayloadComponent } from "./smart";

describe("EvseSmartPayloadComponent", () => {
    let fixture: ComponentFixture<EvseSmartPayloadComponent>;
    let component: EvseSmartPayloadComponent;
    let payload: EvseSmartPayload;
    let vehicle: EdgeConfig.Component;

    const controllerId = "ctrlEvseSingle0";
    const vehicleId = "evseElectricVehicle0";

    beforeEach(async () => {
        const config = DummyConfig.from(
            DummyConfig.Component.EVSE_CONTROLLER_SINGLE(controllerId),
            DummyConfig.Component.EVSE_ELECTRIC_VEHICLE_GENERIC(vehicleId),
        );
        vehicle = config.components[vehicleId];

        const edge = DummyConfig.dummyEdge({});
        spyOn(edge, "getConfigSignal").and.returnValue(signal(config));

        await TestBed.configureTestingModule({
            imports: [EvseSmartPayloadComponent],
            providers: [
                provideTranslateService(),
                {
                    provide: Service,
                    useValue: {
                        currentEdge: signal(edge),
                    },
                },
                {
                    provide: RouteService,
                    useValue: {
                        getRouteParam: () => controllerId,
                    },
                },
            ],
        }).compileComponents();

        payload = new EvseSmartPayload();
        fixture = TestBed.createComponent(EvseSmartPayloadComponent);
        component = fixture.componentInstance;
        fixture.componentRef.setInput("payload", signal(payload) as unknown as ModelSignal<EvseSmartPayload>);
    });

    it("calculates Wh from the entered battery percentage", () => {
        component["handlePercentageChange"](changeEvent(33));

        expect(component.payload().value?.whToCharge).toBe(16500);
    });

    it("rounds calculated Wh to an integer", () => {
        configCapacity("49999");
        component["handlePercentageChange"](changeEvent(33));

        expect(component.payload().value?.whToCharge).toBe(16500);
    });

    it("derives the percentage from an existing payload", () => {
        payload.setValue({ class: "Smart", whToCharge: 17500 });

        expect(component["percentage"]()).toBe(35);
    });

    it("rounds derived percentages to avoid floating-point artifacts", () => {
        payload.setValue({ class: "Smart", whToCharge: 28000 });

        expect(component["percentage"]()).toBe(56);
    });

    it("rejects percentages outside the allowed range", () => {
        component["handlePercentageChange"](changeEvent(101));

        expect(component.payload().value?.whToCharge).toBeUndefined();
    });

    it("renders the battery percentage as a range slider", () => {
        fixture.detectChanges();

        expect(fixture.nativeElement.querySelector("ion-range")).not.toBeNull();
        expect(fixture.nativeElement.querySelector("ion-input")).toBeNull();
    });

    it("shows the calculated Wh equivalent", () => {
        const translate = TestBed.inject(TranslateService);
        translate.setTranslation("en", {
            EVSE_SINGLE: {
                SCHEDULE: {
                    BATTERY_CAPACITY_PERCENTAGE: "Charge amount",
                    ENERGY_EQUIVALENT: "Equivalent to {{energy}} with {{capacity}} capacity",
                    MISSING_BATTERY_CAPACITY: "Battery capacity unavailable",
                },
            },
        });
        translate.use("en");

        fixture.detectChanges();
        fixture.nativeElement.querySelector("ion-range").dispatchEvent(changeEvent(10));
        fixture.detectChanges();

        expect((fixture.nativeElement as HTMLElement).textContent).toContain("5 kWh");
        expect((fixture.nativeElement as HTMLElement).textContent).toContain("50 kWh");

        fixture.nativeElement.querySelector("ion-range").dispatchEvent(changeEvent(44));
        fixture.detectChanges();

        expect((fixture.nativeElement as HTMLElement).textContent).toContain("22 kWh");
    });

    it("formats task summaries with kWh instead of raw Wh", () => {
        const translate = TestBed.inject(TranslateService);
        translate.setTranslation("en", {
            EVSE_SINGLE: {
                SCHEDULE: {
                    SMART_EVENTS: {
                        TASK_TITLE: "Smart charging of {{kwh}} kWh",
                    },
                },
            },
        });
        translate.use("en");
        payload.value!.whToCharge = 17500;

        const injector = Injector.create({
            providers: [{ provide: TranslateService, useValue: translate }],
        });

        expect(payload.toPayloadText(injector)).toBe("Smart charging of 17.5 kWh");
    });

    it("returns null for task summary when whToCharge is unset", () => {
        const translate = TestBed.inject(TranslateService);
        const injector = Injector.create({
            providers: [{ provide: TranslateService, useValue: translate }],
        });

        expect(payload.toPayloadText(injector)).toBeNull();
    });

    it("clamps derived percentage to 100 when whToCharge exceeds battery capacity", () => {
        payload.setValue({ class: "Smart", whToCharge: 60000 });

        expect(component["percentage"]()).toBe(100);
    });

    it("does not calculate energy when the vehicle capacity is invalid", () => {
        configCapacity("invalid");

        expect(component["batteryCapacity"]()).toBeNull();

        component["handlePercentageChange"](changeEvent(10));

        expect(component.payload().value?.whToCharge).toBeUndefined();
    });

    function configCapacity(value: string) {
        vehicle.properties.capacity = value;
    }

    function changeEvent(value: number, type = "ionChange"): CustomEvent<RangeChangeEventDetail> {
        return new CustomEvent(type, {
            detail: {
                value,
            },
        });
    }
});
