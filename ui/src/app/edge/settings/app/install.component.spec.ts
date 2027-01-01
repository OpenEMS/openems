import { TestBed } from "@angular/core/testing";
import { ActivatedRoute, Router, provideRouter } from "@angular/router";
import { RouterTestingHarness } from "@angular/router/testing";
import { AngularDelegate, ModalController } from "@ionic/angular";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { routes } from "src/app/app-routing.module";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { PlatFormService } from "src/app/platform.service";
import { PipeComponentsModule } from "src/app/shared/pipe/pipe.module";
import { Pagination } from "src/app/shared/service/pagination";
import { RouteService } from "src/app/shared/service/route/route.service";
import { DummyWebsocket } from "src/app/shared/service/test/dummywebsocket";
import { toProbeRoutes } from "src/app/shared/service/test/probe-routes";
import { Service, Websocket } from "src/app/shared/shared";

describe("InstallAppComponent: install -> update navigation (NG04002 regression)", () => {
    let router: Router;
    let harness: RouterTestingHarness;

    beforeEach(async () => {
        const serviceSpyObject = jasmine.createSpyObj<Service>(
            "Service",
            ["getIsSmartphoneResolution", "getCurrentEdge"],
            {
                getIsSmartphoneResolution: () => false,
            },
        );
        await TestBed.configureTestingModule({
            imports: [PipeComponentsModule],
            providers: [
                provideTranslateService(),
                { provide: Service, useValue: serviceSpyObject },
                { provide: AngularDelegate, useValue: {} },
                { provide: Websocket, useValue: DummyWebsocket },
                TranslateService,
                PlatFormService,
                RouteService,
                Pagination,
                ModalController,
                LiveDataService,
                provideRouter([...toProbeRoutes(routes)]),
            ],
        }).compileComponents();
        router = TestBed.inject(Router);
        harness = await RouterTestingHarness.create();
    });

    function findActivatedRoute(route: ActivatedRoute, path: string): ActivatedRoute | null {
        if (route.snapshot.routeConfig?.path === path) {
            return route;
        }
        for (const child of route.children) {
            const found = findActivatedRoute(child, path);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    it('settings: ["../update"] from app/single/install resolves to app/single/update', async () => {
        await harness.navigateByUrl("/device/edge0/settings/app/single/install?appId=App.Test&name=x");
        const installRoute = findActivatedRoute(router.routerState.root, "app/single/install");
        expect(installRoute).not.toBeNull();

        // same relative navigation as InstallAppComponent after successful install
        await router.navigate(["../update"], {
            relativeTo: installRoute!,
            queryParams: { appId: "App.Test", name: "x" },
        });

        expect(router.url).toContain("/device/edge0/settings/app/single/update");
        expect(router.url).toContain("appId=App.Test");
    });

    it('energy-journey: ["../update"] from appcenter/single/install resolves to appcenter/single/update', async () => {
        await harness.navigateByUrl("/device/edge0/energy-journey/appcenter/single/install?appId=App.Test&name=x");
        const installRoute = findActivatedRoute(router.routerState.root, "appcenter/single/install");
        expect(installRoute).not.toBeNull();

        await router.navigate(["../update"], {
            relativeTo: installRoute!,
            queryParams: { appId: "App.Test", name: "x" },
        });

        expect(router.url).toContain("/device/edge0/energy-journey/appcenter/single/update");
        expect(router.url).toContain("appId=App.Test");
    });

    it('regression guard: plain ["update"] from the install route does NOT match any route (NG04002)', async () => {
        await harness.navigateByUrl("/device/edge0/energy-journey/appcenter/single/install");
        const installRoute = findActivatedRoute(router.routerState.root, "appcenter/single/install");
        expect(installRoute).not.toBeNull();

        await expectAsync(router.navigate(["update"], { relativeTo: installRoute! })).toBeRejectedWithError(/NG04002/);
    });
});
