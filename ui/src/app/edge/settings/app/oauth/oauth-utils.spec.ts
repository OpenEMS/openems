import { InitiateConnect } from "./jsonrpc/initiateConnect";
import { buildOAuthConnectUrl } from "./oauth-utils";

describe("buildOAuthConnectUrl", () => {
    const baseResult: InitiateConnect.Response["result"] = {
        url: "https://auth.example.com/authorize",
        clientId: "client-1",
        scopes: ["openid", "profile"],
        state: "state-1",
        redirectUri: "https://ui.example.com/oauth",
    };

    it("appends all standard OAuth parameters", () => {
        const url = new URL(buildOAuthConnectUrl(baseResult));
        expect(url.toString()).toMatch(/^https:\/\/auth\.example\.com\/authorize\?/);
        expect(url.searchParams.get("client_id")).toBe("client-1");
        expect(url.searchParams.get("response_type")).toBe("code");
        expect(url.searchParams.get("redirect_uri")).toBe("https://ui.example.com/oauth");
        expect(url.searchParams.get("scope")).toBe("openid profile");
        expect(url.searchParams.get("state")).toBe("state-1");
        expect(url.searchParams.has("code_challenge")).toBe(false);
        expect(url.searchParams.has("code_challenge_method")).toBe(false);
    });

    it("appends PKCE parameters when present", () => {
        const url = new URL(
            buildOAuthConnectUrl({ ...baseResult, codeChallenge: "challenge-1", codeChallengeMethod: "S256" }),
        );
        expect(url.searchParams.get("code_challenge")).toBe("challenge-1");
        expect(url.searchParams.get("code_challenge_method")).toBe("S256");
    });

    it("omits both PKCE parameters when the method is empty", () => {
        const url = new URL(
            buildOAuthConnectUrl({ ...baseResult, codeChallenge: "challenge-1", codeChallengeMethod: "" }),
        );
        expect(url.searchParams.has("code_challenge")).toBe(false);
        expect(url.searchParams.has("code_challenge_method")).toBe(false);
    });

    it("form-urlencodes values (scope separator as '+')", () => {
        const search = new URL(buildOAuthConnectUrl(baseResult)).search;
        expect(search).toContain("scope=openid+profile");
        expect(search).toContain("redirect_uri=https%3A%2F%2Fui.example.com%2Foauth");
    });

    it("keeps existing query parameters of a prebuilt provider link and only appends missing ones", () => {
        // prebuilt provider link: existing params win, incl. the provider-owned state; empty clientId is never written
        const url = new URL(
            buildOAuthConnectUrl({
                ...baseResult,
                url: "https://auth.example.com/link?xyz=123&state=old",
                clientId: "",
            }),
        );
        expect(url.searchParams.get("xyz")).toBe("123");
        expect(url.searchParams.get("state")).toBe("old");
        expect(url.searchParams.has("client_id")).toBe(false);
        expect(url.searchParams.get("response_type")).toBe("code");
        expect(url.searchParams.get("redirect_uri")).toBe("https://ui.example.com/oauth");
        expect(url.searchParams.get("scope")).toBe("openid profile");
    });

    it("places parameters in the query part before a fragment", () => {
        const url = new URL(buildOAuthConnectUrl({ ...baseResult, url: "https://auth.example.com/authorize#section" }));
        expect(url.searchParams.get("state")).toBe("state-1");
        expect(url.hash).toBe("#section");
    });

    it("throws TypeError on a relative url", () => {
        expect(() => buildOAuthConnectUrl({ ...baseResult, url: "/authorize" })).toThrowError(TypeError);
    });
});
