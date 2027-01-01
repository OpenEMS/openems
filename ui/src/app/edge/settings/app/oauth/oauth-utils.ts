import { ConnectionState } from "./jsonrpc/getOAuthConnectionState";
import { InitiateConnect } from "./jsonrpc/initiateConnect";

/**
 * Maps the numeric channel value to a ConnectionState.
 *
 * @param channelValue The numeric value received from the channel
 * @returns
 */
export function mapChannelValueToConnectionState(channelValue: number): ConnectionState {
    switch (channelValue) {
        case -1:
            return "UNDEFINED";
        case 0:
            return "NOT_CONNECTED";
        case 1:
            return "EXPIRED";
        case 2:
            return "VALIDATING";
        case 3:
            return "CONNECTED";
    }
    return "UNDEFINED";
}

/**
 * Builds the OAuth connect URL from the InitiateConnect result. A parameter already present in the backend-provided url
 * always wins: providers reject overwriting `client_id`/`redirect_uri`/`scope`, and a prebuilt link's own `state` must
 * stay — the CSRF state of that flow round-trips via the redirect url. Note: searchParams form-urlencodes, so the scope
 * separator is sent as "+" (providers decode both "+" and "%20" as a space).
 *
 * @throws TypeError if result.url is not a valid absolute URL (a relative url would resolve against the current page
 *   and produce a "half-working" link)
 */
export function buildOAuthConnectUrl(result: InitiateConnect.Response["result"]): string {
    const url = new URL(result.url);
    const setIfAbsent = (name: string, value: string) => {
        if (value !== "" && !url.searchParams.has(name)) {
            url.searchParams.set(name, value);
        }
    };
    setIfAbsent("client_id", result.clientId);
    setIfAbsent("response_type", "code");
    setIfAbsent("redirect_uri", result.redirectUri);
    setIfAbsent("scope", result.scopes.join(" "));
    setIfAbsent("state", result.state);
    if (
        result.codeChallenge !== undefined &&
        result.codeChallenge !== "" &&
        result.codeChallengeMethod !== undefined &&
        result.codeChallengeMethod !== ""
    ) {
        setIfAbsent("code_challenge", result.codeChallenge);
        setIfAbsent("code_challenge_method", result.codeChallengeMethod);
    }
    return url.toString();
}
