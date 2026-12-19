// @ts-strict-ignore
import { ChangeDetectionStrategy, Component, computed, DestroyRef, effect, inject, OnDestroy, OnInit, } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { ActivatedRoute, Router } from "@angular/router";
import { distinctUntilChanged, map, skip } from "rxjs";
import { Edge, Service, UserPermission, Websocket } from "src/app/shared/shared";
import { PlatFormService } from "../platform.service";
import { NavigationService } from "../shared/components/navigation/service/navigation.service";
import { Pagination } from "../shared/service/pagination";
import { RouteService } from "../shared/service/route/route.service";
import { UserService } from "../shared/service/user.service";

/** This component is needed as a routing parent and acts as a transit station without being displayed. */
@Component({
    selector: "edge",
    templateUrl: "edge.component.html",
    standalone: false,
    changeDetection: ChangeDetectionStrategy.Eager,
})
export class EdgeComponent implements OnDestroy, OnInit {
    private edge: Edge | null = null;
    private readonly destroyRef = inject(DestroyRef);
    private readonly navigationService = inject(NavigationService);
    private readonly platFormService = inject(PlatFormService);
    private readonly userService = inject(UserService);

    private readonly isSmartphone = computed(() => this.platFormService.getDevice()?.isSmartphone() ?? false);
    private readonly isUserAllowedToSeeFooter = computed(() => {
        const user = this.userService.currentUser();
        if (user === null) {
            return false;
        }
        return UserPermission.isUserAllowedToSeeFooter(user);
    });

    private readonly isHistoryDetailView = computed(() => {
        const url = this.routeService.currentUrl();
        if (url == null) {
            return false;
        }
        const segments = url.split("/");
        return segments.slice(0, -1).includes("history") && !segments.includes("export");
    });

    constructor(
        private routeService: RouteService,
        private service: Service,
        private websocket: Websocket,
        private pagination: Pagination,
        private router: Router,
        private route: ActivatedRoute,
    ) {
        effect(async () => {
            const edge = this.service.currentEdge();
            const edgeId = this.routeService.getRouteParam<string>("edgeId");
            if (!edgeId || !edge || edge.id == this.edge?.id) {
                return;
            }
            this.edge = edge;

            pagination.getAndSubscribeEdge(edge.id);
        });
    }

    public async ngOnInit(): Promise<void> {
        this.route.paramMap
            .pipe(
                map((params) => params.get("edgeId")),
                distinctUntilChanged(),
                skip(1),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((edgeId) => {
                if (edgeId != null) {
                    void this.selectEdge(edgeId);
                }
            });
        const edgeId = this.route.snapshot.paramMap.get("edgeId");
        if (edgeId != null) {
            await this.selectEdge(edgeId);
        }
    }

    public ngOnDestroy(): void {
        this.service.clearCurrentEdge();
    }

    private async selectEdge(edgeId: string): Promise<void> {
        try {
            const edge = await this.service.updateCurrentEdge(edgeId);
            if (this.route.snapshot.paramMap.get("edgeId") !== edgeId) {
                return;
            }
            await this.pagination.subscribeEdge(edge, this.websocket);
            await edge.subscribeScheduleWithState(this.websocket, this.destroyRef);
        } catch {
            if (this.route.snapshot.paramMap.get("edgeId") === edgeId) {
                await this.router.navigate(["index"]);
            }
        }
    }
}
