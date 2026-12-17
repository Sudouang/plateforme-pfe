package td.insta.pfe.stockage;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

/**
 * Stockage S3 (SeaweedFS en local et en recette). Le compartiment est créé au premier dépôt s'il
 * n'existe pas. Un stockage injoignable répond 503 : l'opération est annulée, rien n'est perdu.
 */
@Component
public class StockageS3 implements Stockage, DisposableBean {

    private static final Logger LOG = LoggerFactory.getLogger(StockageS3.class);

    private final S3Client s3;
    private final String compartiment;
    private volatile boolean compartimentPret;

    public StockageS3(@Value("${app.stockage.endpoint}") String endpoint,
            @Value("${app.stockage.access-key}") String cle, @Value("${app.stockage.secret-key}") String secret,
            @Value("${app.stockage.bucket}") String compartiment) {
        this.s3 = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1)
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(cle, secret)))
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .build();
        this.compartiment = compartiment;
    }

    @Override
    public void ranger(String cle, byte[] contenu, String typeMime) {
        try {
            preparer();
            s3.putObject(r -> r.bucket(compartiment).key(cle).contentType(typeMime), RequestBody.fromBytes(contenu));
        } catch (SdkException e) {
            throw indisponible(e);
        }
    }

    @Override
    public byte[] lire(String cle) {
        try {
            return s3.getObjectAsBytes(r -> r.bucket(compartiment).key(cle)).asByteArray();
        } catch (SdkException e) {
            throw indisponible(e);
        }
    }

    @Override
    public void supprimer(String cle) {
        try {
            s3.deleteObject(r -> r.bucket(compartiment).key(cle));
        } catch (SdkException e) {
            // Un fichier orphelin ne gêne personne : on le signale sans faire échouer l'opération.
            LOG.warn("Suppression impossible de {} : {}", cle, e.getMessage());
        }
    }

    private void preparer() {
        if (compartimentPret) {
            return;
        }
        try {
            s3.headBucket(r -> r.bucket(compartiment));
        } catch (NoSuchBucketException e) {
            s3.createBucket(r -> r.bucket(compartiment));
        }
        compartimentPret = true;
    }

    private static ResponseStatusException indisponible(SdkException e) {
        LOG.error("Stockage des fichiers injoignable", e);
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Le stockage des fichiers est momentanément indisponible. Réessayez dans quelques minutes.");
    }

    @Override
    public void destroy() {
        s3.close();
    }
}
