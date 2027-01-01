package io.openems.edge.predictor.solariance;

import io.openems.common.channel.Level;
import io.openems.common.types.OpenemsType;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.predictor.api.prediction.Predictor;

public interface PredictorSolariance extends Predictor, OpenemsComponent {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		HTTP_STATUS_CODE(Doc.of(OpenemsType.INTEGER) //
				.text("HTTP status code of the last forecast request; -1 if the API could not be reached")), //
		STATUS_AUTHENTICATION_FAILED(Doc.of(Level.WARNING) //
				.text("Solariance refused the access token (HTTP 401)")), //
		STATUS_REFUSED(Doc.of(Level.WARNING) //
				.text("Solariance refused the forecast (HTTP 403); see RefusedReason")), //
		REFUSED_REASON(Doc.of(OpenemsType.STRING) //
				.text("Reason Solariance gave for the last refusal, e.g. system_locked or not_owner")), //
		STATUS_RATE_LIMITED(Doc.of(Level.WARNING) //
				.text("The hourly request limit of the Solariance account is reached (HTTP 429)")), //
		STATUS_SERVER_ERROR(Doc.of(Level.WARNING) //
				.text("Unable to get a forecast from Solariance: server error, no connection or unreadable answer")), //
		STATUS_NO_FORECAST_YET(Doc.of(Level.INFO) //
				.text("Solariance has no forecast for the system yet (HTTP 204)")), //
		STATUS_UPLOAD_FAILED(Doc.of(Level.WARNING) //
				.text("Unable to upload the measured production to Solariance")), //
		THIRD_PARTY_USAGE_NOT_ACCEPTED(Doc.of(Level.INFO) //
				.text("The measured production is not uploaded because third-party usage is not accepted in Meta")) //
		;

		private final Doc doc;

		private ChannelId(Doc doc) {
			this.doc = doc;
		}

		@Override
		public Doc doc() {
			return this.doc;
		}
	}
}
