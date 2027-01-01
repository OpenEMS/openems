import { Pipe, PipeTransform, inject } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { getWeatherCodeInfo } from "../models/weather-code-info";

@Pipe({ name: "weatherCodeDescription", pure: false })
export class WeatherCodeDescriptionPipe implements PipeTransform {
    private translate = inject(TranslateService);

    transform(weatherCode: number, isDay: boolean): string {
        return getWeatherCodeInfo(weatherCode, isDay).description(this.translate);
    }
}
