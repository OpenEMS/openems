import { Component } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideRouter, Router, Routes } from "@angular/router";
import { CookieService } from "ngx-cookie-service";
import { oauthRedirectFunction } from "./app-routing.module";

const STATE = "3c2f8a1e-6b4d-4c8e-9f0a-1b2c3d4e5f60";

@Component({ template: "" })
class TargetPage {}

describe("oauthRedirectFunction", () => {
    let cookies: jasmine.SpyObj<CookieService>;
    let router: Router;

    beforeEach(() => {
        cookies = jasmine.createSpyObj<CookieService>("CookieService", ["get"]);
        TestBed.configureTestingModule({
            providers: [
                provideRouter([
                    { path: "", redirectTo: oauthRedirectFunction("login"), pathMatch: "full" },
                    { path: "login", component: TargetPage },
                    { path: "oauthcallback", component: TargetPage },
                    { path: "device/:edgeId/settings/app/oauth", component: TargetPage },
                ] satisfies Routes),
                { provide: CookieService, useValue: cookies },
            ],
        });
        router = TestBed.inject(Router);
    });

    it("should redirect to the oauth state href keeping query params encoded", async () => {
        cookies.get.and.returnValue(JSON.stringify({ href: "/device/edge0/settings/app/oauth" }));

        await router.navigateByUrl(`/?code=a%26b%23c%25d%2Be&state=${STATE}`);

        expect(router.url).toBe(`/device/edge0/settings/app/oauth?code=a%26b%23c%25d%2Be&state=${STATE}`);
    });

    it("should resolve a relative oauth state href from the root", async () => {
        cookies.get.and.returnValue(JSON.stringify({ href: "oauthcallback" }));

        await router.navigateByUrl(`/?code=abc&state=${STATE}`);

        expect(router.url).toBe(`/oauthcallback?code=abc&state=${STATE}`);
    });

    it("should redirect to the default route without a state", async () => {
        await router.navigateByUrl("/?code=abc");

        expect(router.url).toBe("/login?code=abc");
    });

    it("should redirect to the default route without an oauth state cookie", async () => {
        cookies.get.and.returnValue("");

        await router.navigateByUrl(`/?code=abc&state=${STATE}`);

        expect(router.url).toBe(`/login?code=abc&state=${STATE}`);
    });
});
