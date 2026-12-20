import { Component } from "@angular/core";
import { Route, Routes } from "@angular/router";
import { energyJourneyRoutes } from "src/app/edge/settings/energy-journey/energy-journey-routing.module";
import { settingsRoutes } from "src/app/edge/settings/settings-routing.module";
import { newNavigationRoutes } from "src/app/shared/components/navigation/navigation-routing.module";

/**
 * Replaces every component and guard of the given routes with a dummy probe component, so that route matching and
 * relative navigation can be tested without instantiating the real components.
 *
 * @param routes The routes to probe, e.g. the root `routes` of the app-routing.module
 * @param parentPath The accumulated path of the parent routes, used to resolve lazy loaded children
 */
export function toProbeRoutes(routes: Routes, parentPath = ""): Routes {
    return routes.map((route): Route => {
        if (route.redirectTo != null) {
            return {
                path: route.path,
                pathMatch: route.pathMatch,
                redirectTo: route.redirectTo,
            };
        }

        const children = getResolvedChildren(route, parentPath);

        return {
            path: route.path,
            matcher: route.matcher,
            pathMatch: route.pathMatch,
            children,
            component: RouteProbeComponent,
            canActivate: [],
            canActivateChild: [],
            canDeactivate: [],
            canMatch: [],
            resolve: {},
        };
    });
}

@Component({
    standalone: true,
    template: "",
})
class RouteProbeComponent {}

/* Unfortunately there is no way to inject lazy loaded routes synchronously and throughout unit tests */
function getResolvedChildren(route: Route, parentPath: string): Routes | undefined {
    const fullPath = [parentPath, route.path ?? ""]
        .filter((part) => part.length > 0)
        .join("/")
        .replace(/\/+/g, "/");

    if (route.children != null) {
        return toProbeRoutes(route.children, fullPath);
    }

    if (route.loadChildren == null) {
        return undefined;
    }

    // No way around this
    switch (fullPath) {
        case "device/:edgeId":
        case "device/:edgeId/live":
        case "device/:edgeId/favorites":
            return toProbeRoutes(newNavigationRoutes, fullPath);

        case "device/:edgeId/settings":
        case "device/:edgeId/profile/settings":
        case "device/:edgeId/live/settings":
            return toProbeRoutes(settingsRoutes, fullPath);

        case "device/:edgeId/energy-journey":
        case "device/:edgeId/live/energy-journey":
            return toProbeRoutes(energyJourneyRoutes, fullPath);

        default:
            return undefined;
    }
}
