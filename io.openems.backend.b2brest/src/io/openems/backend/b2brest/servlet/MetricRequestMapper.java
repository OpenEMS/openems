package io.openems.backend.b2brest.servlet;

import org.eclipse.jetty.http.pathmap.MatchedResource;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;

public interface MetricRequestMapper {

	/**
	 * Maps the request path to a metric name.
	 * 
	 * @param request  the request
	 * @param response the response
	 * @param match    the matched path; {@link MatchedResource#getPathMatch()}
	 * @param info     the path info; {@link MatchedResource#getPathInfo()}
	 * @return the metric name, or null if the request should not be mapped to a
	 *         metric
	 */
	String mapRequestPath(Request request, Response response, String match, String info);

}
