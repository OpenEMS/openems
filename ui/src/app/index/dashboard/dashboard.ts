import { ChangeDetectionStrategy, Component, OnDestroy } from "@angular/core";
import { EnergymonitorComponentModule } from "src/app/edge/live/energymonitor/energymonitor.module";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { SystemStatusComponent } from "src/app/shared/components/status/system/system-status.component";
import { JsonRpcUtils } from "src/app/shared/jsonrpc/jsonrpcutils";
import { GetEdgeRequest } from "src/app/shared/jsonrpc/request/getEdgeRequest";
import { SubscribeEdgesRequest } from "src/app/shared/jsonrpc/request/subscribeEdgesRequest";
import { GetEdgeResponse } from "src/app/shared/jsonrpc/response/getEdgeResponse";
import { Edge, Service } from "src/app/shared/shared";
import { DateUtils } from "src/app/shared/utils/date/dateutils";
import { StringUtils } from "src/app/shared/utils/string/string.utils";
import { environment } from "src/environments";

/**
 * This class represents a dashboard of multiple edges shown simultaneously. You can switch between profiles as well as
 * manually add and remove edges to the dashboard.
 */
@Component({
    templateUrl: "./dashboard.html",
    styleUrl: "./dashboard.scss",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, SystemStatusComponent, EnergymonitorComponentModule],
})
export class Dashboard implements OnDestroy {
    private environment = environment;

    private edges: {
        [edgeId: string]: {
            edge?: Edge;
        };
    } = {};

    constructor(private service: Service) {}

    ngOnDestroy() {
        this.removeAll();
    }

    getEdges() {
        return this.edges;
    }

    async addEdge(eventInput: string | number | null | undefined) {
        if (typeof eventInput === "string") {
            const edgeId = eventInput;
            if (StringUtils.getTrailingNumber(edgeId)) {
                const edge = await this.fetchEdge(edgeId);
                if (edge) {
                    // The websocket will read this edge from metadata instead of assigning a random current edge
                    this.registerEdgeInMetadata(edge);
                    this.edges[edgeId] = { edge: edge };
                    await this.subscribeEdges();
                }
            }
        }
    }

    removeEdge(edgeId: string) {
        this.edges[edgeId].edge?.unsubscribeAllChannels(this.service.websocket);
        this.unregisterEdgeFromMetadata(edgeId);
        const { [edgeId]: removed, ...remaining } = this.edges;
        this.edges = remaining;
    }

    removeAll() {
        for (const edgeId in this.edges) {
            this.removeEdge(edgeId);
        }
    }

    private async fetchEdge(edgeId: string): Promise<Edge | null> {
        const req = new GetEdgeRequest({ edgeId: edgeId });
        const [error, result] = await JsonRpcUtils.handle(this.service.websocket.sendRequest<GetEdgeResponse>(req));

        if (error) {
            console.error(error.message);
            return null;
        }

        if (!result) {
            return null;
        }

        const rawEdge = result.result.edge;
        return new Edge(
            rawEdge.id,
            rawEdge.comment,
            rawEdge.producttype,
            rawEdge.version,
            rawEdge.role,
            rawEdge.isOnline,
            rawEdge.lastmessage,
            rawEdge.sumState,
            DateUtils.stringToDate(rawEdge.firstSetupProtocol?.toString() ?? null),
            {},
        );
    }

    private registerEdgeInMetadata(edge: Edge) {
        const value = this.service.metadata.value;
        value.edges[edge.id] = edge;
        this.service.metadata.next(value);
    }

    private unregisterEdgeFromMetadata(edgeId: string) {
        const value = this.service.metadata.value;
        const {
            user: _,
            edges: { [edgeId]: _removed, ...rest },
        } = value;
        this.service.metadata.next({ user: value.user, edges: rest });
    }

    private async subscribeEdges() {
        await JsonRpcUtils.handle(
            this.service.websocket.sendStatefulRequest(new SubscribeEdgesRequest({ edges: Object.keys(this.edges) })),
        );
    }
}
