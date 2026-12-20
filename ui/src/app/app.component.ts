// @ts-strict-ignore
import { ChangeDetectionStrategy, Component, computed, inject, OnDestroy, OnInit } from "@angular/core";
import { Meta, Title } from "@angular/platform-browser";
import { Router } from "@angular/router";
import { SplashScreen } from "@capacitor/splash-screen";
import { MenuController, ModalController, NavController, Platform, ToastController } from "@ionic/angular";
import { Subject, Subscription } from "rxjs";
import { takeUntil } from "rxjs/operators";
import { environment } from "../environments";
import { PlatFormService } from "./platform.service";
import { NavigationService } from "./shared/components/navigation/service/navigation.service";
import { LayoutRefreshService } from "./shared/service/layoutRefreshService";
import { RouteService } from "./shared/service/route/route.service";
import { UserService } from "./shared/service/user.service";
import { Service, UserPermission, Websocket } from "./shared/shared";
import { TutorialTargetId } from "./shared/tour/tutorial-target-id";
import { Language } from "./shared/type/language";

@Component({
    selector: "app-root",
    templateUrl: "app.component.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false,
})
export class AppComponent implements OnInit, OnDestroy {
    public environment = environment;
    public backUrl: string | boolean = "/";
    public enableSideMenu: boolean;
    public isSystemLogEnabled: boolean = false;

    protected isSmartphone: boolean = false;

    private readonly tutorialTargetId = TutorialTargetId;
    private ngUnsubscribe: Subject<void> = new Subject<void>();
    private readonly userService: UserService = inject(UserService);
    private subscription: Subscription = new Subscription();

    private readonly isUserAllowedToSeeOverview = computed(() => {
        const user = this.userService.currentUser();
        if (user === null) {
            return false;
        }
        return UserPermission.isUserAllowedToSeeOverview(user);
    });

    private readonly isUserAllowedToSeeDashboard = computed(() => {
        const user = this.userService.currentUser();
        if (user === null) {
            return false;
        }
        return UserPermission.isUserAllowedToSeeDashboard(user);
    });

    constructor(
        private platform: Platform,
        public menu: MenuController,
        public modalCtrl: ModalController,
        public router: Router,
        public service: Service,
        public toastController: ToastController,
        public websocket: Websocket,
        private meta: Meta,
        private appService: PlatFormService,
        private title: Title,
        protected navigationService: NavigationService,
        protected navCtrl: NavController,
        private routeService: RouteService,
        private layoutRefresh: LayoutRefreshService,
    ) {
        service.setLang(Language.getCurrentLanguage());

        this.isSmartphone = this.service.getIsSmartphoneResolution();

        this.subscription.add(
            // The new navigation maintains its own parent-child history, so handle back presses here first.
            // Fall back to Ionic when there is no parent node or the new navigation is not active.
            this.platform.backButton.subscribeWithPriority(10, (processNextHandler) => {
                if (
                    NavigationService.isNewNavigation(
                        this.userService.currentUser(),
                        this.service.currentEdge()?.getConfigSignal()(),
                    )
                ) {
                    const parentNode = this.navigationService.currentNode()?.parent;
                    if (parentNode != null) {
                        void this.navigationService.navigateAbsolute(parentNode);
                        return;
                    }
                }

                processNextHandler();
            }),
        );

        this.appService.listen();
        SplashScreen.hide();
    }

    public navigateToUser() {
        const prev = this.routeService.getCurrentUrl();
        const base = prev.replace(/^\//, "");
        const userUrl = base + "/user";

        this.navCtrl.navigateRoot(userUrl);
        this.menu.close();
    }

    ngOnDestroy() {
        this.ngUnsubscribe.next();
        this.ngUnsubscribe.complete();
        this.subscription.unsubscribe();
    }

    ngOnInit() {
        // Checks if sessionStorage is not null, undefined or empty string
        if (localStorage.getItem("DEBUGMODE")) {
            this.environment.debugMode = JSON.parse(localStorage.getItem("DEBUGMODE"));
        }

        this.service.notificationEvent.pipe(takeUntil(this.ngUnsubscribe)).subscribe(async (notification) => {
            const toast = await this.toastController.create({
                message: notification.message,
                position: "top",
                duration: 2000,
                buttons: [
                    {
                        text: "Ok",
                        role: "cancel",
                    },
                ],
            });
            toast.present();
        });

        this.platform.ready().then(() => {
            // OEM colors exist only after ionic is initialized, so the notch color has to be set here
            const notchColor = getComputedStyle(document.documentElement).getPropertyValue("--ion-color-background");
            this.meta.updateTag({ name: "theme-color", content: notchColor });

            this.appService.handleResize(this.platform, this.service, this.ngUnsubscribe);
        });

        this.title.setTitle(environment.edgeShortName);
    }

    /**
     * Called by the router-outlet (activate) event on every route change. Triggers a delayed window resize so chart
     * components recalculate their dimensions (WCAG 1.4.4 compliance).
     */
    private onActivate(_event: any): void {
        this.layoutRefresh.request(300);
    }
}
