# One free Oracle server with the whole app on it. Oracle's Resource Manager runs this from a form, see docs/18-oracle.md.
terraform {
  required_version = ">= 1.2"
  required_providers {
    oci = { source = "oracle/oci" }
  }
}

provider "oci" {
  region = var.region
}

data "oci_identity_availability_domains" "all" {
  compartment_id = var.tenancy_ocid
}

data "oci_core_images" "ubuntu" {
  compartment_id           = var.compartment_ocid
  operating_system         = "Canonical Ubuntu"
  operating_system_version = "24.04"
  shape                    = local.shape
  sort_by                  = "TIMECREATED"
  sort_order               = "DESC"
}

locals {
  shape   = "VM.Standard.A1.Flex"
  address = "${var.address_name}.duckdns.org"
  # Web pages and the certificate. SSH only when he gave a key.
  open = merge({ web = 80, https = 443 }, var.ssh_public_key == "" ? {} : { ssh = 22 })
}

resource "oci_core_vcn" "money" {
  compartment_id = var.compartment_ocid
  display_name   = "money"
  cidr_blocks    = ["10.0.0.0/16"]
}

resource "oci_core_internet_gateway" "money" {
  compartment_id = var.compartment_ocid
  vcn_id         = oci_core_vcn.money.id
  display_name   = "money"
}

resource "oci_core_route_table" "money" {
  compartment_id = var.compartment_ocid
  vcn_id         = oci_core_vcn.money.id
  display_name   = "money"
  route_rules {
    destination       = "0.0.0.0/0"
    network_entity_id = oci_core_internet_gateway.money.id
  }
}

resource "oci_core_security_list" "money" {
  compartment_id = var.compartment_ocid
  vcn_id         = oci_core_vcn.money.id
  display_name   = "money"
  egress_security_rules {
    destination = "0.0.0.0/0"
    protocol    = "all"
  }
  dynamic "ingress_security_rules" {
    for_each = local.open
    content {
      source   = "0.0.0.0/0"
      protocol = "6" # TCP
      tcp_options {
        min = ingress_security_rules.value
        max = ingress_security_rules.value
      }
    }
  }
  ingress_security_rules {
    source   = "0.0.0.0/0"
    protocol = "17" # UDP, for HTTP/3
    udp_options {
      min = 443
      max = 443
    }
  }
}

resource "oci_core_subnet" "money" {
  compartment_id    = var.compartment_ocid
  vcn_id            = oci_core_vcn.money.id
  display_name      = "money"
  cidr_block        = "10.0.0.0/24"
  route_table_id    = oci_core_route_table.money.id
  security_list_ids = [oci_core_security_list.money.id]
}

resource "oci_core_instance" "money" {
  compartment_id      = var.compartment_ocid
  availability_domain = data.oci_identity_availability_domains.all.availability_domains[0].name
  display_name        = "money"
  shape               = local.shape
  # Inside the free amount (2 processors, 12 GB). Only 3 GB on purpose: Oracle may take back a free server that uses
  # less than 20% of its processor, its network and its memory. infra/tests/server_check.sh measures what the app uses.
  shape_config {
    ocpus         = 2
    memory_in_gbs = 3
  }
  source_details {
    source_type             = "image"
    source_id               = data.oci_core_images.ubuntu.images[0].id
    boot_volume_size_in_gbs = 50
  }
  create_vnic_details {
    subnet_id        = oci_core_subnet.money.id
    assign_public_ip = true
  }
  instance_options {
    are_legacy_imds_endpoints_disabled = true
  }
  metadata = merge({
    user_data = base64encode(templatefile("${path.module}/first-start.sh.tftpl", {
      app_name      = var.app_name
      app_username  = var.app_username
      app_password  = var.app_password
      address_name  = var.address_name
      address_token = var.address_token
    }))
  }, var.ssh_public_key == "" ? {} : { ssh_authorized_keys = var.ssh_public_key })

  # The data is on this server. A newer Ubuntu or a changed form must never replace it with an empty one.
  lifecycle {
    ignore_changes = [source_details, metadata, availability_domain]
  }
}

output "app_url" {
  description = "Your app. It opens some minutes after this job is done."
  value       = "https://${local.address}"
}

output "progress_url" {
  description = "Shows how far the first start is, until the app is there."
  value       = "http://${oci_core_instance.money.public_ip}"
}
