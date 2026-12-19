// @ts-strict-ignore
import { Directive, inject } from "@angular/core";
import { Router } from "@angular/router";
import { JsonRpcUtils } from "../jsonrpc/jsonrpcutils";
import { SubscribeEdgesRequest } from "../jsonrpc/request/subscribeEdgesRequest";
import { Edge, Websocket } from "../shared";
import { States } from "../states/states";
import { Service } from "./service";

@Directive()
export class Pagination {
    private readonly service = inject(Service);
    private readonly router = inject(Router);
    private subscribedEdgeId: Edge["id"] | null = null;

    public getAndSubscribeEdge(edgeId: Edge["id"]): Promise<void> {
        return new Promise<void>((resolve, reject) => {
            this.getEdge(edgeId, this.service.websocket)
                .then(async (edge) => {
                    await this.subscribeEdge(edge, this.service.websocket);
                    this.service.websocket.state.set(States.EDGE_SELECTED);
                    resolve();
                })
                .catch(() => {
                    this.router.navigate(["index"]);
                    reject();
                });
        });
    }

    public async getEdge(edgeId: Edge["id"], websocket: Websocket): Promise<Edge> {
        const edge = this.service.currentEdge();
        if (States.isAtLeast(websocket.state(), States.EDGE_SELECTED) && edge != null && edge.id === edgeId) {
            return Promise.resolve(edge);
        }
        return new Promise<Edge>((res) => {
            res(this.service.updateCurrentEdge(edgeId));
        });
    }

    public async subscribeEdge(edge: Edge | null, websocket: Websocket): Promise<void> {
        if (!edge) {
            throw new Error("Cannot subscribe to an edge: no edge selected.");
        }

        // TODO: Remove when only new ui design exists, this component is initialiazed twice due to rendering issues, problem exists because of app.component.html
        if (States.isAtLeast(websocket.state(), States.EDGE_SUBSCRIBED) && this.subscribedEdgeId === edge.id) {
            return;
        }

        const req = new SubscribeEdgesRequest({ edges: [edge.id] });
        const [err, _result] = await JsonRpcUtils.handle(this.service.websocket.sendStatefulRequest(req));

        if (err) {
            throw err;
        }

        this.subscribedEdgeId = edge.id;
        this.service.websocket.state.set(States.EDGE_SUBSCRIBED);
        edge.subscribeChannelsOnReconnect(websocket);
        void edge.resubscribeSchedule(websocket);
        return Promise.resolve();
    }
}
