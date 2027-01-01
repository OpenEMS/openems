import { inject, NgModule } from "@angular/core";
import { NoPreloading, RedirectFunction, Router, RouterModule, Routes } from "@angular/router";
import { CookieService } from "ngx-cookie-service";
import { EdgeComponent } from "./edge/edge.component";
import { DelayedSellToGridChartOverviewComponent } from "./edge/history/delayedselltogrid/symmetricpeakshavingchartoverview/delayedselltogridchartoverview.component";
import { HistoryComponent as EdgeHistoryComponent } from "./edge/history/history.component";
import { HistoryDataService } from "./edge/history/historydataservice";
import { HistoryParentComponent } from "./edge/history/historyparent.component";
import { CommonAutarchyOverviewComponent as CommonAutarchyHistoryOverviewComponent } from "./edge/live/common/autarchy/history/overview/overview";
import { CommonConsumptionHistoryOverviewComponent } from "./edge/live/common/consumption/history/overview/overview";
import { CommonConsumptionDetailsOverviewComponent } from "./edge/live/common/consumption/history/phase-accurate/overview/overview";
import { CommonGridDetailsExternalLimitationOverviewComponent } from "./edge/live/common/grid/history/details/external-limitation/overview/details.overview";
import { CommonGridDetailsPhaseAccurateOverviewComponent } from "./edge/live/common/grid/history/details/phase-accurate/overview/details.overview";
import { CommonGridOverviewComponent } from "./edge/live/common/grid/history/overview/overview";
import { CommonProductionHistoryOverviewComponent } from "./edge/live/common/production/history/overview/overview";
import { CommonProductionDetailsOverviewComponent } from "./edge/live/common/production/history/phase-accurate/overview/overview";
import { CommonSelfconsumptionOverviewComponent as SelfconsumptionChartOverviewComponent } from "./edge/live/common/selfconsumption/history/overview/overview";
import { ControllerChannelThresholdOverviewComponent as ChannelthresholdChartOverviewComponent } from "./edge/live/Controller/Channelthreshold/history/overview/overview";
import { ControllerChpOverviewComponent } from "./edge/live/Controller/ChpSoc/history/overview/overview";
import { ControllerEnerixOverviewComponent } from "./edge/live/Controller/EnerixControl/history/overview/overview";
import { ControllerEssGridOptimizedChargeOverviewComponent } from "./edge/live/Controller/Ess/GridOptimizedCharge/history/overview/overview";
import { ControllerEssTimeOfUseTariffOverviewComponent } from "./edge/live/Controller/Ess/TimeOfUseTariff/history/overview/overview";
import { ControllerHeatOverviewComponent } from "./edge/live/Controller/Heat/history/overview/overview";
import { ControllerIoChannelSingleThresholdOverviewComponent } from "./edge/live/Controller/Io/ChannelSingleThreshold/history/overview/overview";
import { ControllerIoFixDigitalOutputDetailsOverviewComponent } from "./edge/live/Controller/Io/FixDigitalOutput/history/details/details.overview";
import { ControllerIoDigitalOutputOverviewComponent } from "./edge/live/Controller/Io/FixDigitalOutput/history/overview/overview";
import { ControllerIoHeatingElementOverviewComponent } from "./edge/live/Controller/Io/HeatingElement/history/overview/overview";
import { ControllerModbusTcpApiOverviewComponent as ModbusTcpApiOverviewComponent } from "./edge/live/Controller/ModbusTcpApi/history/overview/overview";
import { ControllerPeakShavingAsymmetricOverviewComponent as AsymmetricPeakshavingChartOverviewComponent } from "./edge/live/Controller/peak-shaving/Asymmetric/history/overview/overview";
import { ControllerPeakShavingSymmetricOverviewComponent as SymmetricPeakshavingChartOverviewComponent } from "./edge/live/Controller/peak-shaving/symmetric/history/overview/overview";
import { ControllerPeakShavingTimeslotOverviewComponent as TimeslotPeakshavingChartOverviewComponent } from "./edge/live/Controller/peak-shaving/Symmetric_TimeSlot/history/overview/overview";
import { LiveDataService } from "./edge/live/livedataservice";
import { NavigationInfoComponent } from "./edge/live/navigation-info/navigation-info";
import { ScheduleComponent } from "./edge/schedule/schedule";
import { Dashboard } from "./index/dashboard/dashboard";
import { LoginComponent } from "./index/login.component";
import { OverviewComponent } from "./index/overview/overview.component";
import { CurrentAndVoltageOverviewComponent } from "./shared/components/edge/meter/currentVoltage/overview/currentVoltage.overview";
import { EmptyPageComponent } from "./shared/components/navigation/empty-page/empty-page";
import { DataService } from "./shared/components/shared/dataservice";
import { anyOf, hasUserRole, hasUserSettings } from "./shared/guards/functional-guards";
import { suffixMatcher } from "./shared/guards/url-matcher";
import { UserSettings } from "./shared/jsonrpc/shared";
import { OAuthCallBackComponent } from "./shared/service/auth/oauthcallback.component";
import { Role } from "./shared/type/role";
import { ObjectUtils } from "./shared/utils/object/object-utils";
import { UserComponent } from "./user/user.component";

export const history: (/** Determines if titles in headers can be set */ customHeaders: boolean) => Routes = (
    customHeaders,
) => [
    {
        path: "history",
        providers: [
            {
                useClass: HistoryDataService,
                provide: DataService,
            },
        ],
        component: HistoryParentComponent,
        children: [
            {
                path: "",
                component: EdgeHistoryComponent,
            },
            // History Chart Pages
            {
                path: ":componentId/asymmetricpeakshavingchart",
                component: AsymmetricPeakshavingChartOverviewComponent,
            },
            {
                path: ":componentId/delayedselltogridchart",
                component: DelayedSellToGridChartOverviewComponent,
            },
            {
                path: ":componentId/gridOptimizedChargeChart",
                component: ControllerEssGridOptimizedChargeOverviewComponent,
            },
            {
                path: ":componentId/heatingelementchart",
                component: ControllerIoHeatingElementOverviewComponent,
            },
            {
                path: ":componentId/chpchart",
                component: ControllerChpOverviewComponent,
            },
            {
                path: ":componentId/heatmypvchart",
                component: ControllerHeatOverviewComponent,
            },
            {
                path: ":componentId/heatchart",
                component: ControllerHeatOverviewComponent,
            },
            {
                path: ":componentId/enerixchart",
                component: ControllerEnerixOverviewComponent,
            },
            {
                path: ":componentId/heatpumpchart",
                loadChildren: () =>
                    import("./edge/live/Controller/Io/Heatpump/history/controller-io-heatpump-history").then(
                        (m) => m.HeatPumpHistory,
                    ),
            },
            {
                path: ":componentId/modbusTcpApi",
                component: ModbusTcpApiOverviewComponent,
            },
            {
                path: ":componentId/time-of-use",
                component: ControllerEssTimeOfUseTariffOverviewComponent,
            },
            {
                path: ":componentId/symmetricpeakshavingchart",
                component: SymmetricPeakshavingChartOverviewComponent,
            },
            {
                path: ":componentId/timeslotpeakshavingchart",
                component: TimeslotPeakshavingChartOverviewComponent,
            },
            {
                path: "autarchychart",
                component: CommonAutarchyHistoryOverviewComponent,
            },
            {
                path: "consumptionchart",
                component: CommonConsumptionHistoryOverviewComponent,
            },
            {
                path: "consumptionchart/:componentId",
                component: CommonConsumptionDetailsOverviewComponent,
            },
            {
                path: "consumptionchart/:componentId/currentVoltage",
                component: CurrentAndVoltageOverviewComponent,
            },
            { path: "gridchart", component: CommonGridOverviewComponent },
            {
                path: "gridchart/externalLimitation",
                component: CommonGridDetailsExternalLimitationOverviewComponent,
            },
            {
                path: "gridchart/:componentId",
                component: CommonGridDetailsPhaseAccurateOverviewComponent,
            },
            {
                path: "gridchart/:componentId/currentVoltage",
                component: CurrentAndVoltageOverviewComponent,
            },
            {
                path: "productionchart",
                component: CommonProductionHistoryOverviewComponent,
            },
            {
                path: "productionchart/:componentId",
                component: CommonProductionDetailsOverviewComponent,
            },
            {
                path: "productionchart/:componentId/currentVoltage",
                component: CurrentAndVoltageOverviewComponent,
            },
            {
                path: "selfconsumptionchart",
                component: SelfconsumptionChartOverviewComponent,
            },
            {
                path: "storagechart",
                loadComponent: () =>
                    import("./edge/live/common/storage/history/overview/overview").then(
                        (m) => m.CommonStorageOverviewComponent,
                    ),
            },

            // Controllers
            {
                path: "channelthresholdchart",
                component: ChannelthresholdChartOverviewComponent,
            },
            {
                path: "channelsinglethresholdchart",
                component: ControllerIoChannelSingleThresholdOverviewComponent,
            },
            {
                path: "digitaloutputchart",
                component: ControllerIoDigitalOutputOverviewComponent,
            },
            {
                path: "digitaloutputchart/:componentId",
                component: ControllerIoFixDigitalOutputDetailsOverviewComponent,
            },
        ],
    },
];

export const routes: Routes = [
    // TODO should be removed in the future
    {
        path: "",
        redirectTo: oauthRedirectFunction("login"),
        pathMatch: "full",
    },
    { path: OAuthCallBackComponent.ID, component: OAuthCallBackComponent },
    {
        path: "login",
        component: LoginComponent,
    },

    { path: "overview", component: OverviewComponent },
    {
        path: "dashboard",
        component: Dashboard,
        canActivate: [anyOf(hasUserRole(Role.ADMIN), hasUserSettings(UserSettings.IS_SERVICE_USER))],
    },

    // Edge Pages
    {
        path: "device/:edgeId",
        component: EdgeComponent,
        children: [
            { path: "", redirectTo: "live", pathMatch: "full" },
            ...history(false), // Needs to be set here, because following path "is overwriting history routes"
            {
                path: "",
                loadChildren: () =>
                    import("./shared/components/navigation/navigation-routing.module").then(
                        (m) => m.NavigationRoutingModule,
                    ),
            },
            {
                path: "live",
                providers: [
                    {
                        useClass: LiveDataService,
                        provide: DataService,
                    },
                ],
                loadChildren: () =>
                    import("./shared/components/navigation/navigation-routing.module").then(
                        (m) => m.NavigationRoutingModule,
                    ),
            },
            {
                path: "settings",
                loadChildren: () =>
                    import("./edge/settings/settings-routing.module").then((m) => m.SettingsRoutingModule),
            },
            {
                path: "energy-journey",
                loadChildren: () =>
                    import("./edge/settings/energy-journey/energy-journey-routing.module").then(
                        (m) => m.EnergyJourneyRoutingModule,
                    ),
            },
            {
                path: "energy-journey/index",
                children: [],
            },
            {
                path: "favorites",
                children: [
                    {
                        path: "",
                        loadComponent: () =>
                            import("./shared/components/navigation/favorite/page/favorite-page").then(
                                (m) => m.FavoritePageComponent,
                            ),
                        pathMatch: "full",
                    },
                    {
                        path: "",
                        loadChildren: () =>
                            import("./shared/components/navigation/navigation-routing.module").then(
                                (m) => m.NavigationRoutingModule,
                            ),
                    },
                ],
            },
            {
                path: "profile",
                children: [
                    { path: "", component: EmptyPageComponent, pathMatch: "full" },
                    {
                        path: "settings",
                        loadChildren: () =>
                            import("./edge/settings/settings-routing.module").then((m) => m.SettingsRoutingModule),
                    },
                    {
                        path: "user",
                        component: UserComponent,
                    },
                ],
            },
            {
                path: "schedule",
                children: [{ path: "", component: ScheduleComponent, pathMatch: "full" }],
            },
            {
                matcher: suffixMatcher("navigation-info"),
                component: NavigationInfoComponent,
            },
        ],
    },

    { path: "demo", component: LoginComponent },
    {
        matcher: suffixMatcher("user"),
        component: UserComponent,
    },
    {
        matcher: suffixMatcher("changelog"),
        loadChildren: () => import("./changelog/changelog.module").then((m) => m.ChangelogModule),
    },
    // Fallback
    { path: "**", pathMatch: "full", redirectTo: "index" },
];

export const appRoutingProviders: any[] = [];

@NgModule({
    imports: [
        RouterModule.forRoot(routes, {
            preloadingStrategy: NoPreloading,
            paramsInheritanceStrategy: "always",
        }),
    ],
    exports: [RouterModule],
})
export class AppRoutingModule {}

/**
 * Creates a RedirectFunction, which checks for a state parameter in the query parameters and also the active oauth
 * state if both are present navigates to the active oauth state.
 *
 * @param defaultRoute The default route to navigate to if no oauth state is present
 * @returns The created RedirectFunction
 */
export function oauthRedirectFunction(defaultRoute: string): RedirectFunction {
    return (redirectData) => {
        const state = redirectData.queryParams["state"] as string | undefined;
        if (state === undefined || state === "") {
            return defaultRoute;
        }

        const cookieService = inject(CookieService);
        const oauthRedirectState = ObjectUtils.parseFromString<{ href: string }>(
            cookieService.get("oauthredirectstate"),
        );
        if (oauthRedirectState == null) {
            return defaultRoute;
        }

        // queryParams are already decoded; let the UrlSerializer re-encode them instead of hand-building the string.
        const router = inject(Router);
        return router.createUrlTree([oauthRedirectState.href], {
            queryParams: redirectData.queryParams,
        });
    };
}
