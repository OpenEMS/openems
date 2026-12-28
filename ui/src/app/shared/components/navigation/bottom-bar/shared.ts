import { TranslateService } from "@ngx-translate/core";
import { SharedConsumption } from "src/app/edge/live/common/consumption/shared/shared";
import { SharedGrid } from "src/app/edge/live/common/grid/shared/shared";
import { SharedProduction } from "src/app/edge/live/common/production/shared/shared";
import { SharedStorage } from "src/app/edge/live/common/storage/shared/shared";
import { SharedWeather } from "src/app/edge/live/common/weather/shared/shared";
import { EnergyJourneyShared } from "src/app/edge/settings/energy-journey/shared/shared";
import { OverviewComponent } from "src/app/index/overview/overview.component";
import { User } from "src/app/shared/jsonrpc/shared";
import { Service } from "src/app/shared/shared";
import { Widgets } from "src/app/shared/type/widgets";
import { UserComponent } from "src/app/user/user.component";
import { EnergyScheduler } from "../../edge/config-components/energy/energy";
import { Edge } from "../../edge/edge";
import { EdgeConfig } from "../../edge/edgeconfig";
import { NavigationId, NavigationTree } from "../shared";

export namespace SharedBottomNavigationBar {
    export function getNavigationTree(
        edge: Edge,
        config: EdgeConfig,
        translate: TranslateService,
        service: Service,
        user: User,
    ): NavigationTree[] {
        return [
            OverviewComponent.getNavigationTree(user, translate, service),
            getCockpitNavigationTree(edge, config, translate),
            getScheduleNavigationTree(translate, edge, config),
            getFavoritesNavigationTree(edge, translate),
            EnergyJourneyShared.getNavigationTree(edge, config, translate),
            getProfileNavigationTree(user, translate),
        ].filter((e) => e !== null);
    }

    export function getFavoritesNavigationTree(edge: Edge, translate: TranslateService): NavigationTree | null {
        if (edge == null || !edge.isOnline) {
            return null;
        }

        return new NavigationTree(
            NavigationId.FAVORITES,
            { baseString: "favorites" },
            { name: "oe-favorites", filledName: "oe-favorites-filled", color: "dark" },
            translate.instant("MENU.FAVORITES"),
            "label",
            [],
            null,
            { accordionOpenedOnDefault: true, hideFavorite: true },
        );
    }

    export function getConsumptionChildren(
        config: EdgeConfig,
        edge: Edge,
        translate: TranslateService,
    ): NavigationTree[] {
        const consumptionMeters = config
            .getComponentsImplementingNature("io.openems.edge.meter.api.ElectricityMeter")
            .filter((component) => component.isEnabled && config.isTypeConsumptionMetered(component));

        const consumptionMetered = config.getComponentsByFactories(
            "Evse.Controller.Single",
            "Evcs.Cluster.PeakShaving",
            "Controller.IO.HeatingElement",
            "Controller.Io.HeatPump.SgReady",
            "Controller.ChannelThreshold",
            "Controller.IO.ChannelSingleThreshold",
            "Controller.Io.FixDigitalOutput",
            "Controller.CHP.SoC",
        );

        const heatComponents = config?.getComponentsImplementingNature("io.openems.edge.heat.api.Heat");
        const allComponents = [...consumptionMeters, ...consumptionMetered, ...heatComponents];
        const componentIds = new Set(allComponents.map((component) => component.id));

        const widgets = (config?.widgets?.list ?? []).filter((widget) => componentIds.has(widget.componentId));

        return Widgets.getControllerNavigationTrees(edge, translate, config, widgets).map(
            (el) => new NavigationTree(...el),
        );
    }

    export function getCockpitNavigationTree(
        edge: Edge,
        config: EdgeConfig,
        translate: TranslateService,
    ): NavigationTree | null {
        const weatherComponent = config.getFirstComponentByFactoryId("Weather.OpenMeteo");
        const storage = SharedStorage.getNavigationTree(edge, translate, config);
        const grid = SharedGrid.getNavigationTree(edge, config, translate);
        const production = SharedProduction.getNavigationTree(edge, config, translate);
        const consumption = SharedConsumption.getNavigationTree(edge, config, translate);
        const weather = weatherComponent !== null ? SharedWeather.getNavigationTree(translate, weatherComponent) : null;

        return new NavigationTree(
            NavigationId.LIVE,
            { baseString: "live" },
            { name: "oe-cockpit", filledName: "oe-cockpit-filled" },
            translate.instant("MENU.COCKPIT"),
            "icon",
            edge.isOnline
                ? [production, consumption, storage, grid, weather]
                      .filter((el) => el !== null)
                      .map((el) => new NavigationTree(...el))
                : [],
            null,
            { accordionOpenedOnDefault: true, hideFavorite: true },
        );
    }

    export function getProfileNavigationTree(user: User, translate: TranslateService): NavigationTree {
        return new NavigationTree(
            "profile",
            { baseString: "profile" },
            { name: "oe-user", filledName: "oe-user-filled" },
            translate.instant("MENU.PROFILE"),
            "icon",
            [
                UserComponent.getNavigationTree(user),
                new NavigationTree(
                    "profile-settings",
                    { baseString: "settings" },
                    { name: "oe-settings" },
                    translate.instant("MENU.EDGE_SYSTEM_SETTINGS"),
                    "label",
                    [
                        new NavigationTree(
                            "profile-settings-profile",
                            { baseString: "profile" },
                            { name: "today-outline" },
                            translate.instant("EDGE.CONFIG.INDEX.SYSTEM_PROFILE"),
                            "label",
                            [],
                            null,
                            { showOrder: "HIDE", hideFavorite: true },
                        ),
                    ],
                    null,
                    { hideFavorite: true },
                ),
            ],
            null,
            { isCommonWidget: true, hideFavorite: true },
        );
    }

    export function getScheduleNavigationTree(
        translate: TranslateService,
        edge: Edge,
        config: EdgeConfig,
    ): NavigationTree | null {
        const energyScheduler = new EnergyScheduler(config, edge);
        if (energyScheduler.isEnergySchedulerV1() || !EnergyScheduler.hasRequiredEdgeVersion(edge)) {
            return null;
        }

        return new NavigationTree(
            NavigationId.SCHEDULE,
            { baseString: "schedule" },
            { name: "oe-schedule", filledName: "oe-schedule-filled" },
            translate.instant("MENU.SCHEDULE"),
            "icon",
            [],
            null,
            { accordionOpenedOnDefault: true },
        );
    }
}
