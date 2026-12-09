package com.pm.patient_service.service.impl;

import com.pm.patient_service.dto.PatientRequestDTO;
import com.pm.patient_service.dto.PatientResponseDTO;
import com.pm.patient_service.exception.EmailAlreadyExistsException;
import com.pm.patient_service.exception.PatientNotFoundException;
import com.pm.patient_service.grpc.BillingServiceGrpcClient;
import com.pm.patient_service.kafka.KafkaProducer;
import com.pm.patient_service.mapper.PatientMapper;
import com.pm.patient_service.model.Patient;
import com.pm.patient_service.repository.PatientRepository;
import com.pm.patient_service.service.PatientService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class PatientServiceImpl implements PatientService {
	private static final Logger log = LoggerFactory.getLogger(PatientServiceImpl.class);
    private final PatientRepository patientRepository;
    private final BillingServiceGrpcClient billingServiceGrpcClient;
    private final KafkaProducer kafkaProducer;
    public PatientServiceImpl(PatientRepository patientRepository, BillingServiceGrpcClient billingServiceGrpcClient,
                              KafkaProducer kafkaProducer) {
        this.patientRepository = patientRepository;
        this.billingServiceGrpcClient = billingServiceGrpcClient;
        this.kafkaProducer = kafkaProducer;
    }
    @Override
    public List<PatientResponseDTO> getPatients() {
        List<Patient> patients = patientRepository.findAll();
		log.info("SOC2+PCI-AUDIT [SOC 2 TSC CC6.1, P4.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.read outcome=success op=PatientServiceImpl.getPatients");
        return patients.stream().map(PatientMapper::toPatientResponseDTO).toList();
    }

    @Override
    public PatientResponseDTO createPatient(PatientRequestDTO patientRequestDTO) {
        if(patientRepository.existsByEmail(patientRequestDTO.email())) {
			log.info("SOC2+PCI-AUDIT [SOC 2 TSC PI1.3, P7.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.write outcome=failure op=PatientServiceImpl.createPatient reason=EmailAlreadyExistsException");
            throw new EmailAlreadyExistsException("A patient with this email "
             + "already exists" + patientRequestDTO.email());
        }
        Patient newPatient = patientRepository.save(PatientMapper.toModel(patientRequestDTO));

        billingServiceGrpcClient.createBillingAccount(newPatient.getId().toString(),
                newPatient.getName(), newPatient.getEmail());

        kafkaProducer.sendEvent(newPatient);

		log.info("SOC2+PCI-AUDIT [SOC 2 TSC PI1.3, P7.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.write outcome=success op=PatientServiceImpl.createPatient");
        return PatientMapper.toPatientResponseDTO(newPatient);
    }

    @Override
    public PatientResponseDTO updatePatient(UUID id, PatientRequestDTO patientRequestDTO) {
        Patient patient = patientRepository.findById(id).orElseThrow(
                () -> new PatientNotFoundException("Patient not found with ID: " + id));

        if(patientRepository.existsByEmailAndIdNot(patientRequestDTO.email(), id)) {
            throw new EmailAlreadyExistsException("A patient with this email "
                    + "already exists" + patientRequestDTO.email());
        }

        patient.setName(patientRequestDTO.name());
        patient.setEmail(patientRequestDTO.email());
        patient.setAddress(patientRequestDTO.address());
        patient.setDateOfBirth(LocalDate.parse(patientRequestDTO.dateOfBirth()));

        Patient updatedPatient = patientRepository.save(patient);
		log.info("SOC2+PCI-AUDIT [SOC 2 TSC PI1.3, P7.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.write outcome=success resource={} op=PatientServiceImpl.updatePatient", id);
		log.info("SOC2+PCI-AUDIT [SOC 2 TSC CC6.1, P4.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.read outcome=success resource={} op=PatientServiceImpl.updatePatient", id);
        return PatientMapper.toPatientResponseDTO(updatedPatient);
    }

    @Override
    public void deletePatient(UUID id) {
        patientRepository.deleteById(id);
		log.info("SOC2+PCI-AUDIT [SOC 2 TSC PI1.3, P7.1; PCI-DSS 4.0.1 Req. 10.2.1.1] action=record.write outcome=success resource={} op=PatientServiceImpl.deletePatient", id);
    }
}
