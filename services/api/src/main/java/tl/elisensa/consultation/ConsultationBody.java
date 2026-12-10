package tl.elisensa.consultation;

/**
 * External bodies MOP consults (DL 9/2022, art. 15(3)). The list is to be confirmed with MOP
 * (open question 8: consultation bodies); each has a Keycloak realm role "body-" + code in kebab case.
 */
public enum ConsultationBody {
    ANLA,              // environment (DL 5/2011)
    FIRE,              // fire service
    EDTL,              // electricity
    BTL,               // water
    CIVIL_PROTECTION
}
