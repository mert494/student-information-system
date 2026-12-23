package com.example.sis.auth;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import com.example.sis.api.contract.*;
import tools.jackson.databind.ObjectMapper;
/** Disabled authentication: only GET /health is public. Enabled: approved auth and guarded Student/Course routes only. No form/basic/default user.
 * No cookie/session authentication: bearer header only; CSRF disabled for stateless transport.
 */
@Configuration(proxyBeanMethods=false)
@EnableWebSecurity
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
public class AuthenticationSecurity {
    @Bean org.springframework.security.authentication.AuthenticationManager rejectUnsupportedAuthentication() {
        return authentication->{throw new org.springframework.security.authentication.BadCredentialsException("Authentication failed");};
    }
    @Bean SecurityFilterChain authenticationChain(HttpSecurity http,ObjectProvider<AccountAuthenticationService> services,
            ObjectMapper mapper,org.springframework.core.env.Environment environment) throws Exception {
        boolean enabled=environment.getProperty("sis.auth.enabled",Boolean.class,false);
        http.csrf(csrf->csrf.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(cache->cache.disable()).formLogin(form->form.disable()).httpBasic(basic->basic.disable())
            .logout(logout->logout.disable())
            .authorizeHttpRequests(requests->{
                requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/health").permitAll();
                if(enabled && services.getIfAvailable()!=null) {
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/auth/login").permitAll();
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/auth/logout").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/api/v1/instructor/course-offerings","/api/v1/instructor/course-offerings/*/students",
                        "/api/v1/instructor/course-offerings/*/registrations/*/grade","/api/v1/me/grades").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.PUT,"/api/v1/instructor/course-offerings/*/registrations/*/grade").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/instructor/course-offerings/*/registrations/*/grade/publication").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/enrollments","/api/v1/students/*/enrollments").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/api/v1/enrollments","/api/v1/enrollments/*").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/api/v1/departments","/api/v1/academic-terms","/api/v1/instructors","/api/v1/course-offerings").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/course-offerings").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/api/v1/course-offerings/*").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.GET,"/api/v1/students","/api/v1/students/*","/api/v1/courses","/api/v1/courses/*").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/students","/api/v1/courses").authenticated();
                    requests.requestMatchers(org.springframework.http.HttpMethod.PATCH,"/api/v1/students/*","/api/v1/courses/*").authenticated();
                }
                requests.anyRequest().denyAll();
            })
            .exceptionHandling(errors->errors.authenticationEntryPoint((req,res,error)->failure(res,mapper,ApiFailure.Kind.UNAUTHENTICATED))
                .accessDeniedHandler((req,res,error)->failure(res,mapper,ApiFailure.Kind.FORBIDDEN)));
        http.addFilterBefore(new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
                    throws ServletException,IOException {
                try {
                    String header=request.getHeader("Authorization");
                    if(header!=null) {
                        var service=services.getIfAvailable();
                        if(service==null || !header.startsWith("Bearer ") || header.length()==7) throw new AuthenticationFailed();
                        AccountPrincipal principal;
                        try {principal=service.authenticate(header.substring(7));}
                        catch(AuthenticationFailed invalid){failure(response,mapper,ApiFailure.Kind.UNAUTHENTICATED);return;}
                        catch(RuntimeException infrastructureFailure){failure(response,mapper,ApiFailure.Kind.UNEXPECTED);return;}
                        var context=SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,List.of()));
                        SecurityContextHolder.setContext(context);
                    }
                    chain.doFilter(request,response);
                } catch(AuthenticationFailed rejected) {failure(response,mapper,ApiFailure.Kind.UNAUTHENTICATED);}
                finally {SecurityContextHolder.clearContext();}
            }
        },AnonymousAuthenticationFilter.class);
        return http.build();
    }
    private static void failure(HttpServletResponse response,ObjectMapper mapper,ApiFailure.Kind kind) throws IOException {
        var mapped=new ApiExceptionMapper().map(new ApiFailure(kind),UUID.randomUUID());
        response.setStatus(mapped.getStatusCode().value());response.setContentType("application/json");
        response.getWriter().write(mapper.writeValueAsString(mapped.getBody()));
    }
}
