package com.ivanfranchin.jpabatch.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.ivanfranchin.jpabatch.AbstractTestcontainers;
import com.ivanfranchin.jpabatch.partner.Partner;
import com.ivanfranchin.jpabatch.partner.PartnerRepository;
import com.ivanfranchin.jpabatch.rest.dto.CreatePartnerRequest;
import com.ivanfranchin.jpabatch.rest.dto.CreateVoucherCodeRequest;
import com.ivanfranchin.jpabatch.rest.dto.PartnerResponse;
import com.ivanfranchin.jpabatch.voucher.VoucherCode;
import com.ivanfranchin.jpabatch.voucher.VoucherCodeRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@AutoConfigureRestTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PartnerVoucherCodeControllerTests extends AbstractTestcontainers {

  @Autowired private RestTestClient restTestClient;

  @Autowired private PartnerRepository partnerRepository;

  @Autowired private VoucherCodeRepository voucherCodeRepository;

  @BeforeEach
  void setUp() {
    partnerRepository.deleteAll();
    voucherCodeRepository.deleteAll();
  }

  @Test
  void testGetPartner() {
    Partner partner = partnerRepository.save(getDefaultPartner());

    PartnerResponse body =
        restTestClient
            .get()
            .uri(String.format(API_PARTNERS_PARTNER_ID_URL, partner.getId()))
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(PartnerResponse.class)
            .getResponseBody();

    assertThat(body).isNotNull();
    assertThat(body.id()).isEqualTo(partner.getId());
    assertThat(body.name()).isEqualTo(partner.getName());
  }

  @Test
  void testGetPartnerNotFound() {
    restTestClient
        .get()
        .uri(String.format(API_PARTNERS_PARTNER_ID_URL, 999L))
        .exchange()
        .expectStatus()
        .isNotFound()
        .expectBody(String.class);
  }

  @Test
  void testCreatePartner() {
    CreatePartnerRequest createPartnerRequest = new CreatePartnerRequest("partner1");

    PartnerResponse body =
        restTestClient
            .post()
            .uri(API_PARTNERS_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .body(createPartnerRequest)
            .exchange()
            .expectStatus()
            .isCreated()
            .returnResult(PartnerResponse.class)
            .getResponseBody();

    assertThat(body).isNotNull();
    assertThat(body.id()).isNotNull();
    assertThat(body.name()).isEqualTo(createPartnerRequest.name());

    assertThat(partnerRepository.findById(body.id()))
        .isPresent()
        .get()
        .extracting(Partner::getName)
        .isEqualTo(createPartnerRequest.name());
  }

  @Test
  void testCreatePartnerWithBlankName() {
    CreatePartnerRequest createPartnerRequest = new CreatePartnerRequest(" ");

    restTestClient
        .post()
        .uri(API_PARTNERS_URL)
        .contentType(MediaType.APPLICATION_JSON)
        .body(createPartnerRequest)
        .exchange()
        .expectStatus()
        .isBadRequest()
        .expectBody(String.class);
  }

  @Test
  void testDeletePartner() {
    Partner partner = partnerRepository.save(getDefaultPartner());

    restTestClient
        .delete()
        .uri(String.format(API_PARTNERS_PARTNER_ID_URL, partner.getId()))
        .exchange()
        .expectStatus()
        .isNoContent()
        .expectBody(Void.class);

    assertThat(partnerRepository.findById(partner.getId())).isNotPresent();
  }

  @Test
  void testDeletePartnerNotFound() {
    restTestClient
        .delete()
        .uri(String.format(API_PARTNERS_PARTNER_ID_URL, 999L))
        .exchange()
        .expectStatus()
        .isNotFound()
        .expectBody(String.class);
  }

  @Test
  void testInsertVoucherCodes() {
    Partner partner = partnerRepository.save(getDefaultPartner());
    CreateVoucherCodeRequest createVoucherCodeRequest =
        new CreateVoucherCodeRequest(Set.of("111", "112", "113"));

    Integer body =
        restTestClient
            .post()
            .uri(String.format(API_PARTNERS_PARTNER_ID_INSERT_VOUCHER_CODES_URL, partner.getId()))
            .contentType(MediaType.APPLICATION_JSON)
            .body(createVoucherCodeRequest)
            .exchange()
            .expectStatus()
            .isCreated()
            .returnResult(Integer.class)
            .getResponseBody();

    assertThat(body).isNotNull();
    assertThat(body).isEqualTo(createVoucherCodeRequest.voucherCodes().size());

    assertThat(partnerRepository.findByIdWithVoucherCodes(partner.getId()))
        .isPresent()
        .get()
        .extracting(p -> p.getVoucherCodes().size())
        .isEqualTo(createVoucherCodeRequest.voucherCodes().size());
  }

  @Test
  void testGetStreamVoucherCodes() {
    Partner partner = partnerRepository.save(getDefaultPartner());
    List<String> codes = List.of("111", "112", "113");
    persistPartnerVoucherCodes(partner, codes);

    String[] body =
        restTestClient
            .get()
            .uri(
                String.format(
                    API_PARTNERS_PARTNER_ID_GET_STREAM_VOUCHER_CODES_URL, partner.getId()))
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(String[].class)
            .getResponseBody();

    assertThat(body).containsExactlyElementsOf(codes);
  }

  @Test
  void testGetStreamVoucherCodesShouldExcludeDeleted() {
    Partner partner = partnerRepository.save(getDefaultPartner());
    persistPartnerVoucherCodes(partner, List.of("111", "112", "113"));

    List<VoucherCode> savedCodes = voucherCodeRepository.findByPartner(partner);
    VoucherCode toDelete = savedCodes.get(0);
    toDelete.setDeleted(true);
    voucherCodeRepository.save(toDelete);

    String[] body =
        restTestClient
            .get()
            .uri(
                String.format(
                    API_PARTNERS_PARTNER_ID_GET_STREAM_VOUCHER_CODES_URL, partner.getId()))
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(String[].class)
            .getResponseBody();

    assertThat(body).doesNotContain(toDelete.getCode());
    assertThat(body).hasSize(2);
  }

  @Test
  void testSoftDeleteOldVoucherCodes() {
    Partner partner = partnerRepository.save(getDefaultPartner());

    List<String> codes = List.of("111", "112");
    persistPartnerVoucherCodes(partner, codes);

    Long body =
        restTestClient
            .put()
            .uri(
                String.format(
                    API_PARTNERS_PARTNER_ID_SOFT_DELETE_OLD_VOUCHER_CODES_URL, partner.getId()))
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(Long.class)
            .getResponseBody();

    assertThat(body).isNotNull();
    assertThat(body).isEqualTo(codes.size());

    assertThat(partnerRepository.findByIdWithVoucherCodes(partner.getId()))
        .isPresent()
        .get()
        .satisfies(p -> {
          assertThat(p.getVoucherCodes()).hasSize(codes.size());
          assertThat(p.getVoucherCodes()).allMatch(v -> v.isDeleted());
        });
  }

  @Test
  void testHardDeleteOldVoucherCodes() {
    Partner partner = partnerRepository.save(getDefaultPartner());

    List<String> codes = List.of("111", "112", "113");
    persistPartnerVoucherCodes(partner, codes);

    Integer body =
        restTestClient
            .delete()
            .uri(
                String.format(
                    API_PARTNERS_PARTNER_ID_HARD_DELETE_OLD_VOUCHER_CODES_URL, partner.getId()))
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(Integer.class)
            .getResponseBody();

    assertThat(body).isNotNull();
    assertThat(body).isEqualTo(codes.size());

    assertThat(partnerRepository.findByIdWithVoucherCodes(partner.getId()))
        .isPresent()
        .get()
        .satisfies(p -> assertThat(p.getVoucherCodes()).isEmpty());
  }

  private Partner getDefaultPartner() {
    Partner partner = new Partner();
    partner.setName("partner1");
    return partner;
  }

  private void persistPartnerVoucherCodes(Partner partner, List<String> codes) {
    List<VoucherCode> voucherCodes =
        codes.stream().map(code -> new VoucherCode(partner, code)).collect(Collectors.toList());
    voucherCodeRepository.saveAll(voucherCodes);
  }

  private static final String API_PARTNERS_URL = "/api/partners";
  private static final String API_PARTNERS_PARTNER_ID_URL = "/api/partners/%s";
  private static final String API_PARTNERS_PARTNER_ID_INSERT_VOUCHER_CODES_URL =
      "/api/partners/%s/insertVoucherCodes";
  private static final String API_PARTNERS_PARTNER_ID_SOFT_DELETE_OLD_VOUCHER_CODES_URL =
      "/api/partners/%s/softDeleteOldVoucherCodes";
  private static final String API_PARTNERS_PARTNER_ID_HARD_DELETE_OLD_VOUCHER_CODES_URL =
      "/api/partners/%s/hardDeleteOldVoucherCodes";
  private static final String API_PARTNERS_PARTNER_ID_GET_STREAM_VOUCHER_CODES_URL =
      "/api/partners/%s/getStreamVoucherCodes";
}
