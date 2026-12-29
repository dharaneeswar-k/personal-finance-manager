# terraform test, with a stand-in for Oracle. Nothing is created.
mock_provider "oci" {
  mock_data "oci_identity_availability_domains" {
    defaults = { availability_domains = [{ name = "abcd:AP-HYDERABAD-1-AD-1", id = "x", compartment_id = "x" }] }
  }
  mock_data "oci_core_images" {
    defaults = { images = [{ id = "ocid1.image.newest" }, { id = "ocid1.image.older" }] }
  }
}

variables {
  tenancy_ocid     = "ocid1.tenancy.test"
  compartment_ocid = "ocid1.tenancy.test"
  region           = "ap-hyderabad-1"
  app_password     = "Sample-password.1"
  address_name     = "sample-money"
  address_token    = "01234567-89ab-cdef-0123-456789abcdef"
}

run "a_free_server" {
  command = apply
  assert {
    condition     = oci_core_instance.money.shape == "VM.Standard.A1.Flex" && oci_core_instance.money.shape_config[0].ocpus <= 2 && oci_core_instance.money.shape_config[0].memory_in_gbs <= 12
    error_message = "It must stay inside Oracle's free amount."
  }
  assert {
    condition     = oci_core_instance.money.source_details[0].source_id == "ocid1.image.newest"
    error_message = "It must use the newest Ubuntu."
  }
  assert {
    condition     = output.app_url == "https://sample-money.duckdns.org"
    error_message = "The address is wrong."
  }
  assert {
    condition     = strcontains(base64decode(oci_core_instance.money.metadata.user_data), "APP_PASSWORD='Sample-password.1'") && !contains(keys(oci_core_instance.money.metadata), "ssh_authorized_keys")
    error_message = "The first start needs his login, and no SSH key."
  }
  assert {
    condition     = toset([for r in oci_core_security_list.money.ingress_security_rules : r.tcp_options[0].min if r.protocol == "6"]) == toset([80, 443])
    error_message = "Only 80 and 443 may be open."
  }
}

run "ssh_only_with_a_key" {
  command = apply
  variables { ssh_public_key = "ssh-ed25519 AAAA sample" }
  assert {
    condition     = contains([for r in oci_core_security_list.money.ingress_security_rules : r.tcp_options[0].min if r.protocol == "6"], 22)
    error_message = "With a key, port 22 opens."
  }
}

run "a_password_that_could_break_the_settings_file" {
  command = plan
  variables { app_password = "it's $(bad) password" }
  expect_failures = [var.app_password]
}

run "a_short_password" {
  command = plan
  variables { app_password = "short" }
  expect_failures = [var.app_password]
}

run "the_whole_address_instead_of_the_name" {
  command = plan
  variables { address_name = "sample-money.duckdns.org" }
  expect_failures = [var.address_name]
}

run "half_a_token" {
  command = plan
  variables { address_token = "01234567" }
  expect_failures = [var.address_token]
}
