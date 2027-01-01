import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ActivatedRoute, convertToParamMap, Router } from "@angular/router";
import { BehaviorSubject } from "rxjs";
import { PlatFormService } from "../platform.service";
import { DummyConfig } from "../shared/components/edge/edgeconfig.spec";
import { NavigationService } from "../shared/components/navigation/service/navigation.service";
import { Pagination } from "../shared/service/pagination";
import { RouteService } from "../shared/service/route/route.service";
import { UserService } from "../shared/service/user.service";
import { Service, Websocket } from "../shared/shared";
import { States } from "../shared/states/states";
import { EdgeComponent } from "./edge.component";

describe("EdgeComponent route changes", () => {
    it("should select and subscribe to a new edge without recreating the component", async () => {
        const params = new BehaviorSubject(convertToParamMap({ edgeId: "edge0" }));
        const route = { paramMap: params, snapshot: { paramMap: params.value } };
        const service = jasmine.createSpyObj<Service>("Service", ["updateCurrentEdge", "clearCurrentEdge"], {
            currentEdge: signal(DummyConfig.dummyEdge({})),
        });
        const websocket = { state: signal(States.EDGE_SUBSCRIBED) };
        const pagination = jasmine.createSpyObj<Pagination>("Pagination", ["subscribeEdge"]);
        pagination.subscribeEdge.and.callFake(async () => {
            expect(websocket.state()).toBe(States.EDGE_SELECTED);
            websocket.state.set(States.EDGE_SUBSCRIBED);
        });
        const createdEdges = new Map<string, ReturnType<typeof DummyConfig.dummyEdge>>();
        service.updateCurrentEdge.and.callFake(async (edgeId: string) => {
            const previousEdge = service.currentEdge();
            if (previousEdge != null && previousEdge.id !== edgeId) {
                void previousEdge.unsubscribeSchedule(websocket as unknown as Websocket);
            }
            const edge = DummyConfig.dummyEdge({ edgeId, version: "2026.10.1" });
            spyOn(edge, "subscribeScheduleWithState").and.resolveTo();
            spyOn(edge, "unsubscribeSchedule").and.resolveTo();
            createdEdges.set(edgeId, edge);
            service.currentEdge.set(edge);
            websocket.state.set(States.EDGE_SELECTED);
            return edge;
        });
        TestBed.configureTestingModule({
            providers: [
                { provide: Service, useValue: service },
                { provide: Websocket, useValue: websocket },
                { provide: Pagination, useValue: pagination },
                { provide: ActivatedRoute, useValue: route },
                { provide: Router, useValue: jasmine.createSpyObj<Router>("Router", ["navigate"]) },
                { provide: RouteService, useValue: { getRouteParam: () => null } },
                { provide: UserService, useValue: { currentUser: () => null } },
                { provide: NavigationService, useValue: {} },
                { provide: PlatFormService, useValue: {} },
            ],
        });
        const component = TestBed.runInInjectionContext(
            () =>
                new EdgeComponent(
                    TestBed.inject(RouteService),
                    service,
                    TestBed.inject(Websocket),
                    pagination,
                    TestBed.inject(Router),
                    TestBed.inject(ActivatedRoute),
                ),
        );
        await component.ngOnInit();
        expect(pagination.subscribeEdge.calls.mostRecent().args[0]?.id).toBe("edge0");
        expect(createdEdges.get("edge0")!.subscribeScheduleWithState).toHaveBeenCalledTimes(1);

        route.snapshot.paramMap = convertToParamMap({ edgeId: "edge1" });
        params.next(route.snapshot.paramMap);
        await Promise.resolve();
        await Promise.resolve();
        expect(service.updateCurrentEdge.calls.allArgs()).toEqual([["edge0"], ["edge1"]]);
        expect(pagination.subscribeEdge.calls.mostRecent().args[0]?.id).toBe("edge1");
        expect(createdEdges.get("edge0")!.unsubscribeSchedule).toHaveBeenCalledTimes(1);
        expect(createdEdges.get("edge1")!.subscribeScheduleWithState).toHaveBeenCalledTimes(1);

        params.next(route.snapshot.paramMap);
        expect(service.updateCurrentEdge).toHaveBeenCalledTimes(2);
        TestBed.resetTestingModule();
        params.next(convertToParamMap({ edgeId: "edge2" }));
        expect(service.updateCurrentEdge).toHaveBeenCalledTimes(2);
    });
});
