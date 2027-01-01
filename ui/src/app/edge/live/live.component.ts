import { ChangeDetectionStrategy, Component, effect, ElementRef, inject, OnDestroy, OnInit, signal, untracked, ViewChild, } from "@angular/core";
import { RefresherCustomEvent } from "@ionic/angular";
import { Subject } from "rxjs";
import { PlatFormService } from "src/app/platform.service";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { LayoutRefreshService } from "src/app/shared/service/layoutRefreshService";
import { UserService } from "src/app/shared/service/user.service";
import { Edge, EdgeConfig, Service, Utils, Websocket } from "src/app/shared/shared";
import { TourService } from "src/app/shared/tour/tour.service";
import { TutorialTargetId } from "src/app/shared/tour/tutorial-target-id";
import { Widgets } from "src/app/shared/type/widgets";
import { DateTimeUtils } from "src/app/shared/utils/datetime/datetime-utils";

@Component({
    selector: "live",
    templateUrl: "./live.component.html",
    standalone: false,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: `
        @media (max-width: 576px) {
            .live-small-padding {
                padding-left: 1em;
                padding-right: 1em;
                padding-top: var(--ion-padding);
            }
        }
    `,
})
export class LiveComponent implements OnDestroy, OnInit {
    @ViewChild("modal", { read: ElementRef }) public modal!: ElementRef;

    protected edge: Edge | null = null;
    protected config: EdgeConfig | null = null;
    protected widgets: Widgets | null = null;
    protected showRefreshDragDown: boolean = false;
    protected showNewFooter: boolean = false;
    protected isTablet: boolean = false;

    private stopOnDestroy: Subject<void> = new Subject<void>();
    private interval: ReturnType<typeof setInterval> | undefined;
    private platformService = inject(PlatFormService);
    private readonly tourService = inject(TourService);
    private readonly tutorialTargetId = TutorialTargetId;

    private isSmartPhoneResolution = signal<boolean>(false);

    constructor(
        public service: Service,
        protected utils: Utils,
        protected websocket: Websocket,
        private dataService: DataService,
        protected navigationService: NavigationService,
        userService: UserService,
        private layoutRefresh: LayoutRefreshService,
    ) {
        this.isTablet = this.platformService.getDevice().isTablet();
        this.isSmartPhoneResolution.set(this.platformService.getDevice().isSmartphone());

        effect(() => {
            const edge = this.service.currentEdge();
            this.edge = edge;

            if (edge === null) {
                return;
            }

            edge?.getFirstValidConfig(websocket)?.then(async (config) => {
                this.config = config;
                this.widgets = await navigationService.getWidgets(config.widgets, userService.currentUser(), edge);
            });
            this.checkIfRefreshNeeded();
        });

        effect(() => {
            if (navigationService.position() !== null && userService.currentUser() != null) {
                untracked(() => this.tourService.startNavigationTourIfNeeded());
            }
        });
    }

    ngOnInit() {
        if (this.widgets?.list) {
            this.showNewFooter =
                this.widgets?.list.filter(
                    (item) => item.name == "Evse.Controller.Single" || item.name == "Controller.IO.Heating.Room",
                )?.length > 0;
        }
        this.layoutRefresh.request(300);
    }

    public ngOnDestroy() {
        clearInterval(this.interval);
        this.stopOnDestroy.next();
        this.stopOnDestroy.complete();
    }

    protected handleRefresh: (ev: RefresherCustomEvent) => void = (ev: RefresherCustomEvent) =>
        this.dataService.refresh(ev);

    protected checkIfRefreshNeeded() {
        this.interval = setInterval(async () => {
            if (this.edge?.isOnline === false) {
                this.showRefreshDragDown = false;
                return;
            }

            const lastUpdate: Date | null = this.dataService.lastUpdated();
            if (lastUpdate == null) {
                this.showRefreshDragDown = true;
                return;
            }
            this.showRefreshDragDown = DateTimeUtils.isDifferenceInSecondsGreaterThan(20, new Date(), lastUpdate);
        }, 5000);
    }
}
