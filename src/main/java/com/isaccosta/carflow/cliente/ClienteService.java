package com.isaccosta.carflow.cliente;

import com.isaccosta.carflow.cliente.dto.AtualizarClienteRequest;
import com.isaccosta.carflow.cliente.dto.CadastroClienteRequest;
import com.isaccosta.carflow.cliente.dto.ClienteResponse;
import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;

    public ClienteService(ClienteRepository clienteRepository) {
        this.clienteRepository = clienteRepository;
    }

    @Transactional
    public ClienteResponse cadastrar(CadastroClienteRequest request) {
        String cpfCnpjNormalizado = request.cpfCnpj().trim();

        if (clienteRepository.existsByCpfCnpj(cpfCnpjNormalizado)) {
            throw new RecursoDuplicadoException(
                    "Já existe um cliente cadastrado com o CPF/CNPJ: %s".formatted(cpfCnpjNormalizado));
        }

        String emailNormalizado = (request.email() != null && !request.email().isBlank())
                ? request.email().trim().toLowerCase()
                : null;

        Cliente cliente = Cliente.builder()
                .nome(request.nome().trim())
                .cpfCnpj(cpfCnpjNormalizado)
                .telefone(request.telefone().trim())
                .email(emailNormalizado)
                .build();

        Cliente salvo = clienteRepository.save(cliente);
        return ClienteResponse.fromEntity(salvo);
    }

    @Transactional(readOnly = true)
    public Page<ClienteResponse> listar(Pageable pageable) {
        return clienteRepository.findAll(pageable)
                .map(ClienteResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(UUID id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Cliente não encontrado com o ID: %s".formatted(id)));

        return ClienteResponse.fromEntity(cliente);
    }

    @Transactional
    public ClienteResponse atualizar(UUID id, AtualizarClienteRequest request) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Cliente não encontrado com o ID: %s".formatted(id)));

        String emailNormalizado = (request.email() != null && !request.email().isBlank())
                ? request.email().trim().toLowerCase()
                : null;

        cliente.setNome(request.nome().trim());
        cliente.setTelefone(request.telefone().trim());
        cliente.setEmail(emailNormalizado);

        Cliente atualizado = clienteRepository.save(cliente);
        return ClienteResponse.fromEntity(atualizado);
    }
}