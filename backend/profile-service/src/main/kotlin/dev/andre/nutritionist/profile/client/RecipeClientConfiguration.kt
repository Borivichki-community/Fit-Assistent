package dev.andre.nutritionist.profile.client

import io.grpc.ChannelCredentials
import io.grpc.Grpc
import io.grpc.InsecureChannelCredentials
import io.grpc.ManagedChannel
import io.grpc.TlsChannelCredentials
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.io.File
import java.time.Duration

/** Как profile-service обращается к recipe-ai-service. Значения по умолчанию — для локального запуска. */
@ConfigurationProperties("profile.clients.recipe")
class RecipeClientProperties(
    val address: String = "localhost:9194",
    val plaintext: Boolean = true,
    val devBypass: Boolean = true,
    val tlsCaCertPath: String? = null,
    val tlsClientCertPath: String? = null,
    val tlsClientKeyPath: String? = null,
    val deadline: Duration = Duration.ofSeconds(2),
)

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RecipeClientProperties::class)
class RecipeClientConfiguration {
    @Bean(name = [RECIPE_CHANNEL], destroyMethod = "shutdownNow")
    fun recipeServiceChannel(properties: RecipeClientProperties): ManagedChannel =
        Grpc.newChannelBuilder(properties.address, credentials(properties)).build()

    private fun credentials(properties: RecipeClientProperties): ChannelCredentials {
        if (properties.plaintext) return InsecureChannelCredentials.create()
        val tls = TlsChannelCredentials.newBuilder()
        properties.tlsCaCertPath?.takeIf { it.isNotBlank() }?.let { tls.trustManager(existingFile(it)) }
        val certificate = properties.tlsClientCertPath?.takeIf { it.isNotBlank() }
        val key = properties.tlsClientKeyPath?.takeIf { it.isNotBlank() }
        if (certificate != null || key != null) {
            require(certificate != null && key != null) { "Both the client certificate and its key are needed for mTLS" }
            tls.keyManager(existingFile(certificate), existingFile(key))
        }
        return tls.build()
    }

    private fun existingFile(path: String): File = File(path).also { require(it.isFile) { "Recipe gRPC TLS file does not exist: $path" } }

    companion object {
        const val RECIPE_CHANNEL = "profileRecipeServiceChannel"
    }
}
