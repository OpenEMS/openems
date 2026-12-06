import { TestBed } from "@angular/core/testing";
import { TranslateModule } from "@ngx-translate/core";
import { BehaviorSubject } from "rxjs";
import { PlatFormService } from "src/app/platform.service";
import { GetEdgeResponse } from "src/app/shared/jsonrpc/response/getEdgeResponse";
import { User } from "src/app/shared/jsonrpc/shared";
import { Edge, Service, Websocket } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { SumState } from "../shared/sumState";
import { Dashboard } from "./dashboard";

describe("Dashboard", () => {
    let dashboard: Dashboard;
    let service: Service;

    const edgeMock: Edge = new Edge(
        "edge1234",
        "Edge Mock",
        "",
        "",
        Role.ADMIN,
        true,
        new Date(),
        SumState.OK,
        null,
        {},
    );

    beforeEach(() => {
        TestBed.configureTestingModule({
            imports: [TranslateModule.forRoot()],
            providers: [Service, PlatFormService],
        });

        const websocket = jasmine.createSpyObj<Websocket>("Websocket", ["sendRequest", "sendStatefulRequest"]);
        websocket.sendRequest.and.resolveTo(
            new GetEdgeResponse("", {
                edge: edgeMock,
            }),
        );
        websocket.sendStatefulRequest.and.resolveTo();
        const metadata: BehaviorSubject<{
            user: User;
            edges: { [edgeId: string]: Edge };
        }> = new BehaviorSubject({ user: new User("", "", "admin", null, true, {}), edges: {} });

        service = TestBed.inject(Service);
        service.websocket = websocket;
        service.metadata.next(metadata.value);

        dashboard = new Dashboard(service);
    });

    it("Empty", () => {
        expect(dashboard.getEdges()).toEqual({});
    });

    it("Add and remove edges", async () => {
        await dashboard.addEdge("edge1");
        await dashboard.addEdge("edge2");
        await dashboard.addEdge("edge3");
        await dashboard.addEdge("edge4");
        await dashboard.addEdge("edge5");
        expect(Object.keys(dashboard.getEdges())).toEqual(["edge1", "edge2", "edge3", "edge4", "edge5"]);
        dashboard.removeEdge("edge3");
        expect(Object.keys(dashboard.getEdges())).toEqual(["edge1", "edge2", "edge4", "edge5"]);
        dashboard.removeAll();
        expect(Object.keys(dashboard.getEdges())).toEqual([]);
    });
});
