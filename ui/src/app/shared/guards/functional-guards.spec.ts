import { Location } from "@angular/common";
import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ActivatedRouteSnapshot, RouterStateSnapshot } from "@angular/router";
import { firstValueFrom, isObservable, of } from "rxjs";
import { User } from "../jsonrpc/shared";
import { UserService } from "../service/user.service";
import { Service } from "../shared";
import { Role } from "../type/role";
import { anyOf, hasEdgeRole, hasEnvironmentBackend, hasUserRole, hasUserSettings } from "./functional-guards";

describe("functional-guards", () => {
    const createState = (url: string): RouterStateSnapshot => ({ url }) as RouterStateSnapshot;
    const createRoute = (selector?: unknown): ActivatedRouteSnapshot =>
        ({
            component: selector === undefined ? null : { SELECTOR: selector },
        }) as unknown as ActivatedRouteSnapshot;

    let locationSpy: jasmine.SpyObj<Location>;
    let serviceSpy: jasmine.SpyObj<Service>;
    let currentUserSignal: ReturnType<typeof signal<User | null>>;
    let warnSpy: jasmine.Spy;

    beforeEach(() => {
        locationSpy = jasmine.createSpyObj<Location>("Location", ["back"]);
        serviceSpy = jasmine.createSpyObj<Service>("Service", ["getCurrentEdge"]);
        currentUserSignal = signal<User | null>(null);
        warnSpy = spyOn(console, "warn");

        TestBed.configureTestingModule({
            providers: [
                { provide: Location, useValue: locationSpy },
                { provide: Service, useValue: serviceSpy },
                { provide: UserService, useValue: { currentUser: currentUserSignal } },
            ],
        });
    });

    it("anyOf returns true when any guard passes and false otherwise", async () => {
        const allowGuard = anyOf(
            () => false,
            () => of(true),
        );
        const denyGuard = anyOf(
            () => false,
            () => Promise.resolve(false),
        );

        const allowResult = TestBed.runInInjectionContext(() => allowGuard(createRoute(), createState("/allowed")));
        const denyResult = TestBed.runInInjectionContext(() => denyGuard(createRoute(), createState("/denied")));

        expect(isObservable(allowResult)).toBeTrue();
        expect(isObservable(denyResult)).toBeTrue();
        if (isObservable(allowResult)) {
            expect(await firstValueFrom(allowResult)).toBeTrue();
        }
        if (isObservable(denyResult)) {
            expect(await firstValueFrom(denyResult)).toBeFalse();
        }
    });

    it("hasEdgeRole emits false, warns with component SELECTOR and navigates back when role is insufficient", async () => {
        serviceSpy.getCurrentEdge.and.resolveTo({ role: Role.GUEST } as Awaited<ReturnType<Service["getCurrentEdge"]>>);
        const guard = hasEdgeRole(Role.ADMIN);

        const result = TestBed.runInInjectionContext(() => guard(createRoute("oe-admin-page"), createState("/admin")));

        expect(isObservable(result)).toBeTrue();
        if (isObservable(result)) {
            expect(await firstValueFrom(result)).toBeFalse();
        }
        expect(warnSpy).toHaveBeenCalledWith(
            "Routing Failed. Reason: User not allowed to access [component:oe-admin-page]",
        );
        expect(locationSpy.back).toHaveBeenCalledTimes(1);
    });

    it("hasEdgeRole emits true without warning when role is sufficient", async () => {
        serviceSpy.getCurrentEdge.and.resolveTo({ role: Role.ADMIN } as Awaited<ReturnType<Service["getCurrentEdge"]>>);
        const guard = hasEdgeRole(Role.ADMIN);

        const result = TestBed.runInInjectionContext(() => guard(createRoute("oe-admin-page"), createState("/admin")));

        expect(isObservable(result)).toBeTrue();
        if (isObservable(result)) {
            expect(await firstValueFrom(result)).toBeTrue();
        }
        expect(warnSpy).not.toHaveBeenCalled();
        expect(locationSpy.back).not.toHaveBeenCalled();
    });

    it("hasUserRole warns with state url when component SELECTOR is missing and navigates back", () => {
        currentUserSignal.set(new User("u1", "User", "guest", "en", false, {}));
        const guard = hasUserRole(Role.ADMIN);

        const allowed = TestBed.runInInjectionContext(() => guard(createRoute(), createState("/users")));

        expect(allowed).toBeFalse();
        expect(warnSpy).toHaveBeenCalledWith("Routing Failed. Reason: User not allowed to access [component:/users]");
        expect(locationSpy.back).toHaveBeenCalledTimes(1);
    });

    it("hasUserSettings warns and denies access when the setting is missing", async () => {
        currentUserSignal.set(new User("u1", "User", "owner", "en", false, {}));
        const guard = hasUserSettings("isDeveloper");

        const allowed = await TestBed.runInInjectionContext(() =>
            guard(createRoute("oe-dev-page"), createState("/dev")),
        );

        expect(allowed).toBeFalse();
        expect(warnSpy).toHaveBeenCalledWith(
            "Routing Failed. Reason: User not allowed to access [component:oe-dev-page]",
        );
    });

    it("hasEnvironmentBackend warns and navigates back when backend does not match", () => {
        const guard = hasEnvironmentBackend("OpenEMS Backend");

        const allowed = TestBed.runInInjectionContext(() =>
            guard(createRoute("oe-backend-page"), createState("/backend")),
        );

        expect(allowed).toBeFalse();
        expect(warnSpy).toHaveBeenCalledWith(
            "Routing Failed. Reason: Environment backend not allowed to access [component:oe-backend-page]",
        );
        expect(locationSpy.back).toHaveBeenCalledTimes(1);
    });
});
