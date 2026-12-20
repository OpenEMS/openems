import { CUSTOM_ELEMENTS_SCHEMA } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { ActivatedRoute, Params } from "@angular/router";
import { AngularDelegate, ModalController } from "@ionic/angular";
import { provideTranslateService } from "@ngx-translate/core";
import { Subject, Observable, of } from "rxjs";
import { PlatFormService } from "src/app/platform.service";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { RouteService } from "src/app/shared/service/route/route.service";
import { CurrentData, Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";

import { HeatScheduleComponent } from "./schedule.component";

describe("ControllerHeatScheduleComponent", () => {
    let fixture: ComponentFixture<HeatScheduleComponent>;
    let component: HeatScheduleComponent;
    let routeServiceMock: {
        params: Observable<Params>;
        getRouteParam: jasmine.Spy<(paramName: string) => string>;
        currentUrl: () => null;
        getCurrentUrlWithoutLeading: () => string | null;
    };
    const edgeMock = {
        subscribeChannels: jasmine.createSpy("subscribeChannels"),
        unsubscribeFromChannels: jasmine.createSpy("unsubscribeFromChannels"),
        currentData: new Subject<CurrentData>(),
        roleIsAtLeast: jasmine.createSpy("roleIsAtLeast").and.returnValue(true),
    };
    const configMock = {
        components: {},
        getComponent: jasmine.createSpy("getComponent").and.returnValue(null),
        getComponentSafely: jasmine.createSpy("getComponentSafely").and.returnValue(null),
    };
    const serviceMock = {
        getCurrentEdge: jasmine.createSpy("getCurrentEdge").and.resolveTo(edgeMock as unknown as Edge),
        getConfig: jasmine.createSpy("getConfig").and.resolveTo(configMock as unknown as EdgeConfig),
        toast: jasmine.createSpy("toast"),
        websocket: {},
        isSmartphoneResolution: false,
        currentEdge: () => null,
    };

    beforeEach(async () => {
        routeServiceMock = {
            params: of({}),
            getRouteParam: jasmine.createSpy("getRouteParam").and.returnValue("heat0"),
            currentUrl: () => null,
            getCurrentUrlWithoutLeading: () => "",
        };

        await TestBed.configureTestingModule({
            teardown: { destroyAfterEach: false },
            imports: [HeatScheduleComponent],
            providers: [
                provideTranslateService(),
                { provide: Websocket, useValue: {} },
                { provide: ActivatedRoute, useValue: { params: of({ componentId: "heat0" }) } },
                { provide: Service, useValue: serviceMock },
                { provide: ModalController, useValue: {} },
                { provide: AngularDelegate, useValue: {} },
                { provide: RouteService, useValue: routeServiceMock },
                NavigationService,
                PlatFormService,
            ],
            schemas: [CUSTOM_ELEMENTS_SCHEMA],
        }).compileComponents();

        fixture = TestBed.createComponent(HeatScheduleComponent);
        component = fixture.componentInstance;
        (component as unknown as { edge: unknown }).edge = {
            unsubscribeFromChannels: jasmine.createSpy("unsubscribeFromChannels"),
        };
    });

    it("isAskomaReadOnly should be true when component is Heat.Askoma and readonly", async () => {
        await applyComponentConfig(createHeatComponent("Heat.Askoma", true));

        expect((component as unknown as { isAskomaReadOnly: boolean }).isAskomaReadOnly).toBeTrue();
    });

    it("isAskomaReadOnly should be false when component is Heat.Askoma but not readonly", async () => {
        await applyComponentConfig(createHeatComponent("Heat.Askoma", false));

        expect((component as unknown as { isAskomaReadOnly: boolean }).isAskomaReadOnly).toBeFalse();
    });

    it("isAskomaReadOnly should be false when component is not Heat.Askoma", async () => {
        await applyComponentConfig(createHeatComponent("Heat.Other", true));

        expect((component as unknown as { isAskomaReadOnly: boolean }).isAskomaReadOnly).toBeFalse();
    });

    async function applyComponentConfig(heatComponent: EdgeConfig.Component): Promise<void> {
        const config = {
            getComponent: jasmine.createSpy("getComponent").and.returnValue(heatComponent),
        } as unknown as EdgeConfig;

        await component.updateComponent(config);
    }

    function createHeatComponent(factoryId: string, readOnly: boolean): EdgeConfig.Component {
        return new EdgeConfig.Component("heat0", "Heat", true, false, factoryId, { readOnly });
    }
});
