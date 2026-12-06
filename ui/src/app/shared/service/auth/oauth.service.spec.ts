import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { URLOpenListenerEvent } from "@capacitor/app";
import { ModalController } from "@ionic/angular";
import { TranslateLoader, TranslateModule } from "@ngx-translate/core";
import { CookieService } from "ngx-cookie-service";
import { Theme } from "src/app/edge/history/shared";
import { PlatFormService } from "src/app/platform.service";
import { User } from "../../jsonrpc/shared";
import { Language, MyTranslateLoader } from "../../type/language";
import { RouteService } from "../route/route.service";
import { Service } from "../service";
import { UserService } from "../user.service";
import { Websocket } from "../websocket";
import { AuthenticateWithOAuthResponse } from "./jsonrpc";
import { OAuthService } from "./oauth.service";

describe("OAuthService", () => {
    let service: OAuthService;
    let cookieServiceSpy: jasmine.SpyObj<CookieService>;
    let websocketSpy: jasmine.SpyObj<Websocket>;
    const userServiceSpyObj = jasmine.createSpyObj<UserService>("UserService", ["currentUser"], {
        currentUser: signal(new User("", "", "admin", "", true, { theme: Theme.LIGHT })),
    });
    beforeEach(() => {
        cookieServiceSpy = jasmine.createSpyObj<CookieService>("CookieService", ["check", "get", "set", "delete"]);
        websocketSpy = jasmine.createSpyObj<Websocket>("Websocket", ["logout", "sendRequest"]);
        TestBed.configureTestingModule({
            imports: [
                TranslateModule.forRoot({
                    loader: { provide: TranslateLoader, useClass: MyTranslateLoader },
                    fallbackLang: Language.DEFAULT.key,
                }),
            ],
            providers: [
                { provide: CookieService, useValue: cookieServiceSpy },
                { provide: UserService, useValue: userServiceSpyObj },
                PlatFormService,
                Service,
                OAuthService,
                RouteService,
                { provide: ModalController, useValue: {} },
            ],
        });
        service = TestBed.inject(OAuthService);
        TestBed.inject(Service).websocket = websocketSpy;
    });

    it("should be created", () => {
        expect(service).toBeTruthy();
    });

    describe("-getCode", () => {
        it("should extract code from valid URL with query parameters", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=abc123",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("abc123");
        });

        it("should remove fragment identifier from code", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=abc123#",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("abc123");
        });

        it("should return code without fragment when fragment exists", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=xyz789&state=test#section",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("xyz789");
        });

        it("should return null when no query string exists", () => {
            const event = {
                url: "com.example.app://oauthcallback",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBeNull();
        });

        it("should return null when code parameter is missing", () => {
            const event = {
                url: "com.example.app://oauthcallback?state=test&redirect_uri=http://localhost",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBeNull();
        });

        it("should return null when code parameter is empty", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBeNull();
        });

        it("should handle code with multiple query parameters", () => {
            const event = {
                url: "com.example.app://oauthcallback?state=xyz&code=mycode123&scope=openid",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("mycode123");
        });

        it("should return null when URL split returns empty array", () => {
            const event = {
                url: "?",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBeNull();
        });

        it("should handle code with special characters", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=abc-123_xyz.456",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("abc-123_xyz.456");
        });

        it("should remove only the first fragment marker from code", () => {
            const event = {
                url: "com.example.app://oauthcallback?code=abc123#fragment1",
            } as URLOpenListenerEvent;

            const result = OAuthService["getCode"](event);
            expect(result).toBe("abc123");
        });
    });

    describe("-getTokenByRefreshToken", () => {
        const givenRefreshTokenCookie = (value: string | null) => {
            cookieServiceSpy.check.and.returnValue(value != null);
            cookieServiceSpy.get.and.returnValue(value ?? "");
        };

        const expectLogoutWithoutRequest = async () => {
            expect(await service.getTokenByRefreshToken()).toBeNull();
            expect(websocketSpy.logout).toHaveBeenCalled();
            expect(websocketSpy.sendRequest).not.toHaveBeenCalled();
        };

        it("should logout and return null when no refresh token cookie exists", async () => {
            givenRefreshTokenCookie(null);
            await expectLogoutWithoutRequest();
        });

        it("should logout and return null when refresh token is empty", async () => {
            givenRefreshTokenCookie(JSON.stringify(""));
            await expectLogoutWithoutRequest();
        });

        it("should logout and return null when refresh token cookie is not a string", async () => {
            givenRefreshTokenCookie("123");
            await expectLogoutWithoutRequest();
        });

        it("should delete refresh token cookie, logout and return null when refresh fails", async () => {
            givenRefreshTokenCookie(JSON.stringify("valid-refresh-token"));

            websocketSpy.sendRequest.and.rejectWith(new Error("authentication failed"));
            expect(await service.getTokenByRefreshToken()).toBeNull();

            websocketSpy.sendRequest.and.resolveTo(null as never);
            expect(await service.getTokenByRefreshToken()).toBeNull();

            expect(websocketSpy.logout).toHaveBeenCalledTimes(2);
            expect(cookieServiceSpy.delete).toHaveBeenCalledTimes(2);
            expect(cookieServiceSpy.delete).toHaveBeenCalledWith(OAuthService.REFRESH_TOKEN, "/");
            expect(cookieServiceSpy.set).not.toHaveBeenCalled();
        });

        it("should set tokens and return response on successful refresh", async () => {
            givenRefreshTokenCookie(JSON.stringify("valid-refresh-token"));
            const response = new AuthenticateWithOAuthResponse("0", {
                refreshToken: "new-refresh-token",
                accessToken: "access-token",
                user: new User("", "", "admin", "", true, { theme: Theme.LIGHT }),
            });
            websocketSpy.sendRequest.and.resolveTo(response);

            expect(await service.getTokenByRefreshToken()).toBe(response);

            // untyped spy: CookieService.set's last overload only declares 3 params, but the call passes 4
            expect(cookieServiceSpy.set as jasmine.Spy).toHaveBeenCalledWith(
                OAuthService.REFRESH_TOKEN,
                JSON.stringify("new-refresh-token"),
                14,
                "/",
            );
            expect(websocketSpy.logout).not.toHaveBeenCalled();
        });
    });
});
