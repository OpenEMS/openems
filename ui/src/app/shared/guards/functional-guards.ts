import { Location } from "@angular/common";
import { inject, Injector, runInInjectionContext } from "@angular/core";
import { toObservable } from "@angular/core/rxjs-interop";
import { ActivatedRouteSnapshot, CanActivateFn, createUrlTreeFromSnapshot, GuardResult, RedirectCommand, Router, RouterStateSnapshot, } from "@angular/router";
import { concatMap, filter, first, firstValueFrom, from, isObservable, reduce, takeWhile } from "rxjs";
import { environment } from "src/environments";
import { User, UserSettingsMap } from "../jsonrpc/shared";
import { UserService } from "../service/user.service";
import { Service } from "../shared";
import { Role } from "../type/role";

const getRouteTargetName = (route: ActivatedRouteSnapshot | null | undefined, state: RouterStateSnapshot): string => {
    const component = route?.component as { SELECTOR?: unknown } | null | undefined;
    return typeof component?.SELECTOR === "string" ? component.SELECTOR : state.url;
};

/**
 * Determines if user is allowed to navigate to route, dependent on any passed guards
 *
 * @param guards Multiple guards
 * @returns True if any guard is passed
 */
export const anyOf = (...guards: CanActivateFn[]): CanActivateFn => {
    return (route, state) => {
        const injector = inject(Injector);

        return from(guards).pipe(
            concatMap((guard: CanActivateFn) => {
                const result = runInInjectionContext(injector, () => guard(route, state));
                const result$ = isObservable(result) ? result : from(Promise.resolve(result));
                return result$.pipe(first());
            }),
            takeWhile((result: GuardResult) => result !== true, true),
            reduce<GuardResult, GuardResult>((fallback, result) => {
                if (result === true) {
                    return true;
                }
                return fallback === false ? result : fallback;
            }, false),
        );
    };
};

/**
 * Determines if user is allowed to navigate to route, dependent on edge role
 *
 * @param role The minimum role to have
 * @returns True, if edge.role equals requiredTole (provided in {@link Route.data} )
 */
export const hasEdgeRole = (role: Role) => {
    return (route: ActivatedRouteSnapshot, state: RouterStateSnapshot) => {
        const location = inject(Location);
        const service = inject(Service);
        service.getCurrentEdge().then((edge) => {
            if (edge) {
                const roleIsAtLeast = Role.isAtLeast(edge.role, role);

                if (!roleIsAtLeast) {
                    console.warn(
                        `Routing Failed. Reason: User not allowed to access [component:${getRouteTargetName(route, state)}]`,
                    );
                    location.back();
                }
                return roleIsAtLeast;
            }
            return false;
        });

        return true;
    };
};

/**
 * Determines if user is allowed to navigate to route, dependent on user's global role.
 *
 * @param role The minimum role to have
 * @returns True, if user's global role is greater than or equal to given role.
 */
export const hasUserRole = (role: Role) => {
    return (route: ActivatedRouteSnapshot, state: RouterStateSnapshot) => {
        const location = inject(Location);
        const user = inject(UserService).currentUser();
        const roleIsAtLeast: boolean = user ? user.isAtLeast(role) : false;

        if (!roleIsAtLeast) {
            console.warn(
                `Routing Failed. Reason: User not allowed to access [component:${getRouteTargetName(route, state)}]`,
            );
            location.back();
        }
        return roleIsAtLeast;
    };
};

/**
 * Determines if user is allowed to navigate to route, dependent on properties in user.settings
 *
 * @param route The route snapshot
 * @param state The routerStateSnapshot
 * @returns True, if user.settings includes property
 */
export const hasUserSettings = (key: keyof UserSettingsMap): CanActivateFn => {
    return async (route: ActivatedRouteSnapshot, state: RouterStateSnapshot) => {
        const currentUser$ = toObservable(inject(UserService).currentUser);
        const user: User = await firstValueFrom(
            currentUser$.pipe(filter((u): u is User => u !== null && u !== undefined)),
        );

        const isAllowed = user.settings?.[key] === true;
        if (!isAllowed) {
            console.warn(
                `Routing Failed. Reason: User not allowed to access [component:${getRouteTargetName(route, state)}]`,
            );
        }
        return isAllowed;
    };
};

export const hasEnvironmentBackend = (key: (typeof environment)["backend"]): CanActivateFn => {
    return (route: ActivatedRouteSnapshot, state: RouterStateSnapshot): boolean => {
        const location = inject(Location);
        const isAllowed = environment.backend === key;
        if (!isAllowed) {
            console.warn(
                `Routing Failed. Reason: Environment backend not allowed to access [component:${getRouteTargetName(route, state)}]`,
            );
            location.back();
            return false;
        }
        return true;
    };
};

export const redirectToParentOnReload = (
    route: ActivatedRouteSnapshot,
    state: RouterStateSnapshot,
): boolean | RedirectCommand => {
    const router = inject(Router);

    if (router.navigated) {
        return true;
    }

    const parentRoute = route.parent;
    const hasParentLandingRoute = parentRoute?.routeConfig?.children?.some((child) => child.path === "");

    if (!hasParentLandingRoute) {
        return true;
    }

    return new RedirectCommand(createUrlTreeFromSnapshot(route, ["../"], state.root.queryParams, state.root.fragment), {
        replaceUrl: true,
    });
};
