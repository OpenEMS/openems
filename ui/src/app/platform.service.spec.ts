import { TestBed } from "@angular/core/testing";
import { AlertController, Platform, ToastController } from "@ionic/angular";
import { provideTranslateLoader, provideTranslateService } from "@ngx-translate/core";
import { DeviceDetectorService } from "ngx-device-detector";
import { PlatFormService } from "./platform.service";
import { GetSetupProtocolRequest } from "./shared/jsonrpc/request/getSetupProtocolRequest";
import { Base64PayloadResponse } from "./shared/jsonrpc/response/base64PayloadResponse";
import { Websocket } from "./shared/service/websocket";
import { Language, MyTranslateLoader } from "./shared/type/language";

describe("PlatFormService", () => {
    const createService = (): PlatFormService => {
        TestBed.configureTestingModule({
            providers: [
                provideTranslateService({
                    loader: provideTranslateLoader(MyTranslateLoader),
                    fallbackLang: Language.DEFAULT.key,
                }),
                PlatFormService,
                DeviceDetectorService,
                { provide: AlertController, useValue: {} },
                {
                    provide: ToastController,
                    useValue: jasmine.createSpyObj<ToastController>("ToastController", ["create"]),
                },
                { provide: Platform, useValue: { width: () => 1024, height: () => 768 } },
            ],
        });
        return TestBed.inject(PlatFormService);
    };

    it("should return null from convertBase64ToBlob when response is null", () => {
        const service = createService();

        expect(service.convertBase64ToBlob(null)).toBeNull();
    });

    it("should return null from convertBase64ToBlob when payload is empty", () => {
        const service = createService();
        const response = new Base64PayloadResponse("id-1", { payload: "" });

        expect(service.convertBase64ToBlob(response)).toBeNull();
    });

    it("should decode a base64 payload into a PDF Blob", async () => {
        const service = createService();
        const encoded = btoa("PDF-TEST");
        const response = new Base64PayloadResponse("id-2", { payload: encoded });

        const blob = service.convertBase64ToBlob(response);

        expect(blob).not.toBeNull();
        expect(blob?.type).toBe("application/pdf");
        expect(await blob?.text()).toBe("PDF-TEST");
    });

    it("should return null from Device.sendRequest when file write permissions are denied", async () => {
        const service = createService();
        const device = service.getDevice();
        spyOn(device, "hasFileWritePermissions").and.returnValue(false);
        const websocketSpy = jasmine.createSpyObj<Websocket>("Websocket", ["sendRequest"]);

        const result = await device.sendRequest(new GetSetupProtocolRequest({ setupProtocolId: "1" }), websocketSpy);

        expect(result).toBeNull();
        expect(websocketSpy.sendRequest).not.toHaveBeenCalled();
    });

    it("should forward Device.sendRequest to websocket when file write permissions are granted", async () => {
        const service = createService();
        const device = service.getDevice();
        spyOn(device, "hasFileWritePermissions").and.returnValue(true);
        const expected = new Base64PayloadResponse("id-3", { payload: btoa("OK") });
        const websocketSpy = jasmine.createSpyObj<Websocket>("Websocket", ["sendRequest"]);
        websocketSpy.sendRequest.and.resolveTo(expected);

        const request = new GetSetupProtocolRequest({ setupProtocolId: "2" });
        const result = await device.sendRequest(request, websocketSpy);

        expect(result).toBe(expected);
        expect(websocketSpy.sendRequest).toHaveBeenCalledOnceWith(request);
    });
});
